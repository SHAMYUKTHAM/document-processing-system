package com.documentprocessor.worker;

import com.documentprocessor.dto.DocumentClassificationResult;
import com.documentprocessor.entity.Document;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.service.DocumentService;
import com.documentprocessor.service.TextractService;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.aws.sqs.listener.enabled", havingValue = "true", matchIfMissing = true)
public class TextractResultHandler {

    private static final Logger logger = LoggerFactory.getLogger(TextractResultHandler.class);

    private final DocumentRepository documentRepository;
    private final TextractService textractService;
    private final DocumentService documentService;

    @Value("${app.aws.sqs.completion-queue-url:}")
    private String completionQueueUrl;

    public TextractResultHandler(DocumentRepository documentRepository,
                                 DocumentResultRepository ignoredResultRepository,
                                 TextractService textractService,
                                 DocumentService documentService) {
        this(documentRepository, textractService, documentService);
    }

    @Autowired
    public TextractResultHandler(DocumentRepository documentRepository,
                                 TextractService textractService,
                                 DocumentService documentService) {
        this.documentRepository = documentRepository;
        this.textractService = textractService;
        this.documentService = documentService;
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

            if (document.getStatus() != Document.Status.PROCESSING) {
                logger.info("Skipping Textract completion for document {} in status {}",
                        document.getDocumentId(), document.getStatus());
                return;
            }

            var textractResult = textractService.getDocumentTextDetectionResult(jobId);

            DocumentClassificationResult classification =
                    documentService.saveClassifiedResult(document.getDocumentId(), textractResult.extractedText());

            logger.info("Document processing completed: {} (classified={}, confidence={})",
                    document.getDocumentId(),
                    classification.detectedDocumentType(),
                    classification.classificationConfidence());

        } catch (ObjectOptimisticLockingFailureException e) {
            logger.warn("Concurrent completion update detected; skipping duplicate completion", e);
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