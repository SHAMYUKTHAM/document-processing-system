package com.documentprocessor.worker;

import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.service.TextractService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.aws.messaging.handler.annotation.SqsListener;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sns.model.SNSNotification;

import java.time.LocalDateTime;

@Component
public class TextractResultHandler {

    private static final Logger logger = LoggerFactory.getLogger(TextractResultHandler.class);

    private final DocumentRepository documentRepository;
    private final DocumentResultRepository documentResultRepository;
    private final TextractService textractService;

    @Value("${app.aws.sqs.completion-queue-url}")
    private String completionQueueUrl;

    public TextractResultHandler(DocumentRepository documentRepository,
                                 DocumentResultRepository documentResultRepository,
                                 TextractService textractService) {
        this.documentRepository = documentRepository;
        this.documentResultRepository = documentResultRepository;
        this.textractService = textractService;
    }

    @SqsListener(value = "${app.aws.sqs.completion-queue-url}")
    public void handleTextractCompletion(String message) {
        logger.info("Received Textract completion notification: {}", message);

        try {
            // Parse SNS message
            SNSNotification notification = parseSnsNotification(message);
            if (notification == null) {
                logger.warn("Invalid SNS notification format");
                return;
            }

            // Parse the message body to extract job ID and document info
            // The notification should contain job details
            String jobId = extractJobIdFromNotification(notification);
            if (jobId == null) {
                logger.warn("Could not extract job ID from notification");
                return;
            }

            // Find the document by job ID
            Document document = documentRepository.findByTextractJobId(jobId).orElse(null);
            if (document == null) {
                logger.warn("Document not found for Textract job: {}", jobId);
                return;
            }

            // Check if already completed
            if (document.getStatus() == Document.Status.COMPLETED) {
                logger.info("Document already completed: {}", document.getDocumentId());
                return;
            }

            // Get the Textract results
            var textractResult = textractService.getDocumentTextDetectionResult(jobId);

            // Store the result
            DocumentResult documentResult = DocumentResult.builder()
                    .document(document)
                    .extractedText(textractResult.extractedText())
                    .extractionMetadata("{}")
                    .build();

            documentResultRepository.save(documentResult);

            // Update document status
            document.setStatus(Document.Status.COMPLETED);
            document.setProcessedAt(LocalDateTime.now());
            document.setErrorMessage(null);
            documentRepository.save(document);

            logger.info("Document processing completed: {}", document.getDocumentId());

        } catch (Exception e) {
            logger.error("Error handling Textract completion", e);
        }
    }

    private SNSNotification parseSnsNotification(String message) {
        try {
            if (message.startsWith("{")) {
                // SNS standard format
                return SNSNotification.builder()
                        .message(message)
                        .build();
            }
            return null;
        } catch (Exception e) {
            logger.warn("Failed to parse SNS notification", e);
            return null;
        }
    }

    private String extractJobIdFromNotification(SNSNotification notification) {
        // Parse the notification message to extract job ID
        // SNS sends a JSON message with job details
        try {
            String message = notification.message();
            // Expected format: {" JobId": "...", ...}
            if (message.contains("\"JobId\"")) {
                int start = message.indexOf("\"JobId\"") + 9;
                int end = message.indexOf("\"", start);
                return message.substring(start, end);
            }
            return null;
        } catch (Exception e) {
            logger.warn("Failed to extract job ID from notification", e);
            return null;
        }
    }
}