package com.documentprocessor.worker;

import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.service.TextractService;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@ConditionalOnProperty(name = "app.aws.sqs.listener.enabled", havingValue = "true", matchIfMissing = true)
public class TextractResultHandler {

    private static final Logger logger = LoggerFactory.getLogger(TextractResultHandler.class);

    private final DocumentRepository documentRepository;
    private final DocumentResultRepository documentResultRepository;
    private final TextractService textractService;

    @Value("${app.aws.sqs.completion-queue-url:}")
    private String completionQueueUrl;

    public TextractResultHandler(DocumentRepository documentRepository,
                                 DocumentResultRepository documentResultRepository,
                                 TextractService textractService) {
        this.documentRepository = documentRepository;
        this.documentResultRepository = documentResultRepository;
        this.textractService = textractService;
    }

    @SqsListener("${app.aws.sqs.completion-queue-url:}")
    public void handleTextractCompletion(String message) {
        logger.info("Received Textract completion notification: {}", message);

        try {
            String jobId = extractJobIdFromNotification(message);
            if (jobId == null) {
                logger.warn("Could not extract job ID from notification");
                return;
            }

            Document document = documentRepository.findByTextractJobId(jobId).orElse(null);
            if (document == null) {
                logger.warn("Document not found for Textract job: {}", jobId);
                return;
            }

            if (document.getStatus() == Document.Status.COMPLETED) {
                logger.info("Document already completed: {}", document.getDocumentId());
                return;
            }

            var textractResult = textractService.getDocumentTextDetectionResult(jobId);

            DocumentResult documentResult = DocumentResult.builder()
                    .document(document)
                    .extractedText(textractResult.extractedText())
                    .extractionMetadata("{}")
                    .build();

            documentResultRepository.save(documentResult);

            document.setStatus(Document.Status.COMPLETED);
            document.setProcessedAt(LocalDateTime.now());
            document.setErrorMessage(null);
            documentRepository.save(document);

            logger.info("Document processing completed: {}", document.getDocumentId());

        } catch (Exception e) {
            logger.error("Error handling Textract completion", e);
        }
    }

    private String extractJobIdFromNotification(String message) {
        try {
            if (message.contains("\"JobId\"")) {
                int start = message.indexOf("\"JobId\"") + 9;
                int end = message.indexOf("\"", start);
                return message.substring(start, end);
            }
            return message.trim();
        } catch (Exception e) {
            logger.warn("Failed to extract job ID from notification", e);
            return null;
        }
    }
}