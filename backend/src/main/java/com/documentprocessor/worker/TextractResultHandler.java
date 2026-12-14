package com.documentprocessor.worker;

import com.documentprocessor.dto.DocumentClassificationResult;
import com.documentprocessor.dto.TextractNotification;
import com.documentprocessor.entity.Document;
import com.documentprocessor.exception.TransientProcessingException;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.service.DocumentService;
import com.documentprocessor.service.ProcessingMetricsService;
import com.documentprocessor.service.TextractService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.textract.model.TextractException;

import java.util.Locale;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "app.aws.sqs.listener.enabled", havingValue = "true", matchIfMissing = true)
public class TextractResultHandler {

    private static final Logger logger = LoggerFactory.getLogger(TextractResultHandler.class);

    private final DocumentRepository documentRepository;
    private final TextractService textractService;
    private final DocumentService documentService;
    private final ObjectMapper objectMapper;
    private final ProcessingMetricsService metricsService;

    public TextractResultHandler(DocumentRepository documentRepository,
                                 DocumentResultRepository ignoredResultRepository,
                                 TextractService textractService,
                                 DocumentService documentService) {
        this(documentRepository, textractService, documentService);
    }

    public TextractResultHandler(DocumentRepository documentRepository,
                                 TextractService textractService,
                                 DocumentService documentService) {
        this(documentRepository, textractService, documentService, new ObjectMapper(), Optional.empty());
    }

    @Autowired
    public TextractResultHandler(DocumentRepository documentRepository,
                                 TextractService textractService,
                                 DocumentService documentService,
                                 ObjectMapper objectMapper,
                                 Optional<ProcessingMetricsService> metricsService) {
        this.documentRepository = documentRepository;
        this.textractService = textractService;
        this.documentService = documentService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.metricsService = metricsService != null
                ? metricsService.orElseGet(ProcessingMetricsService::new)
                : new ProcessingMetricsService();
    }

    @SqsListener("${app.aws.sqs.completion-queue-url:}")
    public void handleTextractCompletion(String message) {
        processCompletionNotification(message, false);
    }

    public void processCompletionNotification(String message, boolean rethrowTransient) {
        TextractNotification notification = parseNotification(message);
        if (notification == null || notification.jobId() == null || notification.jobId().isBlank()) {
            logger.warn("Ignored malformed or missing JobId in Textract completion notification");
            return;
        }

        String jobId = notification.jobId().trim();
        Document document = documentRepository.findByTextractJobId(jobId).orElse(null);
        if (document == null) {
            logger.warn("Received Textract notification for unknown jobId={}", jobId);
            return;
        }

        if (document.getStatus() != Document.Status.PROCESSING) {
            logger.info("Skipping Textract notification for documentId={} already in status={}",
                    document.getDocumentId(), document.getStatus());
            return;
        }

        String normalizedStatus = notification.status() == null
                ? "SUCCEEDED"
                : notification.status().trim().toUpperCase(Locale.ROOT);

        if ("FAILED".equals(normalizedStatus)) {
            logger.error("Textract async job FAILED for documentId={} jobId={}",
                    document.getDocumentId(), jobId);
            documentService.markTransientFailure(
                    document.getDocumentId(),
                    "Textract async job reported FAILED (jobId=" + jobId + ")"
            );
            metricsService.recordTextractJobFailed(document.getDocumentId(), jobId);
            return;
        }

        if (!"SUCCEEDED".equals(normalizedStatus) && !"PARTIAL_SUCCESS".equals(normalizedStatus)) {
            logger.warn("Ignored unexpected Textract job status={} for documentId={} jobId={}",
                    normalizedStatus, document.getDocumentId(), jobId);
            return;
        }

        long startedAt = System.nanoTime();
        try {
            var textractResult = textractService.getDocumentTextDetectionResult(jobId);

            DocumentClassificationResult classification =
                    documentService.saveClassifiedResult(document.getDocumentId(), textractResult.extractedText());

            long durationMs = (System.nanoTime() - startedAt) / 1_000_000L;
            metricsService.recordTextractJobCompleted(document.getDocumentId(), jobId, durationMs);
            metricsService.recordDocumentProcessed(document.getDocumentId(), durationMs);

            logger.info("Document {} completed via async Textract notification (status={}, type={}, confidence={})",
                    document.getDocumentId(),
                    normalizedStatus,
                    classification.detectedDocumentType(),
                    classification.classificationConfidence());

        } catch (ObjectOptimisticLockingFailureException e) {
            logger.warn("Concurrent completion update detected for documentId={}; skipping duplicate completion",
                    document.getDocumentId(), e);
        } catch (TextractException e) {
            boolean transientErr = e.statusCode() == 429 || e.statusCode() >= 500;
            handleCompletionError(document.getDocumentId(), jobId, e, transientErr, rethrowTransient);
        } catch (SdkException e) {
            handleCompletionError(document.getDocumentId(), jobId, e, true, rethrowTransient);
        } catch (Exception e) {
            handleCompletionError(document.getDocumentId(), jobId, e, false, rethrowTransient);
        }
    }

    public TextractNotification parseNotification(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(message);
            if (root != null && root.has("Message") && root.get("Message").isTextual()) {
                root = objectMapper.readTree(root.get("Message").asText());
            }
            if (root == null || !root.isObject()) {
                return null;
            }
            return objectMapper.treeToValue(root, TextractNotification.class);
        } catch (Exception ex) {
            logger.warn("Failed to parse Textract SNS/SQS notification JSON cleanly: {}", ex.getMessage());
            return null;
        }
    }

    private void handleCompletionError(String documentId,
                                       String jobId,
                                       Exception e,
                                       boolean transientError,
                                       boolean rethrowTransient) {
        logger.error("Error handling Textract completion for documentId={} jobId={}: {}",
                documentId, jobId, e.getMessage());
        if (transientError) {
            documentService.markTransientFailure(documentId, e.getMessage());
        } else {
            documentService.markProcessingFailed(documentId, e.getMessage());
        }
        metricsService.recordTextractJobFailed(documentId, jobId);
        if (transientError && rethrowTransient) {
            throw new TransientProcessingException("Transient failure handling Textract completion " + jobId, e);
        }
    }
}
