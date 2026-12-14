package com.documentprocessor.worker;

import com.documentprocessor.dto.TextractNotification;
import com.documentprocessor.entity.Document;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.service.DocumentService;
import com.documentprocessor.service.ProcessingMetricsService;
import com.documentprocessor.service.aws.S3EventParser;
import com.documentprocessor.service.aws.S3EventParser.ParsedQueuePayload;
import com.documentprocessor.service.aws.S3EventParser.PayloadKind;
import com.documentprocessor.service.aws.S3EventParser.S3ObjectNotification;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@ConditionalOnProperty(name = "app.aws.sqs.listener.enabled", havingValue = "true", matchIfMissing = true)
public class DeadLetterQueueWorker {

    private static final Logger logger = LoggerFactory.getLogger(DeadLetterQueueWorker.class);

    private final DocumentRepository documentRepository;
    private final DocumentService documentService;
    private final S3EventParser s3EventParser;
    private final ObjectMapper objectMapper;
    private final ProcessingMetricsService metricsService;

    public DeadLetterQueueWorker(DocumentRepository documentRepository,
                                 DocumentService documentService,
                                 S3EventParser s3EventParser,
                                 ObjectMapper objectMapper) {
        this(documentRepository, documentService, s3EventParser, objectMapper, Optional.empty());
    }

    @Autowired
    public DeadLetterQueueWorker(DocumentRepository documentRepository,
                                 DocumentService documentService,
                                 S3EventParser s3EventParser,
                                 ObjectMapper objectMapper,
                                 Optional<ProcessingMetricsService> metricsService) {
        this.documentRepository = documentRepository;
        this.documentService = documentService;
        this.s3EventParser = s3EventParser != null ? s3EventParser : new S3EventParser(new ObjectMapper());
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.metricsService = metricsService != null
                ? metricsService.orElseGet(ProcessingMetricsService::new)
                : new ProcessingMetricsService();
    }

    @SqsListener("${app.aws.sqs.dlq-url:}")
    public void handleUploadDlqMessage(String rawPayload) {
        ParsedQueuePayload parsed = s3EventParser.parse(rawPayload);
        if (parsed.kind() == PayloadKind.INTERNAL_EVENT && parsed.internalEvent() != null) {
            String documentId = parsed.internalEvent().documentId();
            markDlq(documentId, "upload", "Exhausted upload queue retries; moved to Upload DLQ");
            return;
        }
        if (parsed.kind() == PayloadKind.S3_EVENTS) {
            for (S3ObjectNotification notification : parsed.s3Events()) {
                Document doc = documentRepository.findByS3Key(notification.s3Key()).orElse(null);
                if (doc != null) {
                    markDlq(doc.getDocumentId(), "upload", "Exhausted upload queue retries; moved to Upload DLQ");
                } else {
                    metricsService.recordDlqMessage("upload", "unknown:" + notification.s3Key());
                }
            }
            return;
        }
        logger.warn("Received unparseable payload in Upload DLQ: {}", parsed.errorReason());
        metricsService.recordDlqMessage("upload", "unparseable");
    }

    @SqsListener("${app.aws.sqs.completion-dlq-url:}")
    public void handleCompletionDlqMessage(String rawPayload) {
        String jobId = extractJobId(rawPayload);
        if (jobId == null || jobId.isBlank()) {
            logger.warn("Received unparseable payload in Textract Completion DLQ");
            metricsService.recordDlqMessage("completion", "unparseable");
            return;
        }
        Document doc = documentRepository.findByTextractJobId(jobId).orElse(null);
        if (doc == null) {
            logger.warn("Completion DLQ message references unknown jobId={}", jobId);
            metricsService.recordDlqMessage("completion", "unknown:" + jobId);
            return;
        }
        markDlq(doc.getDocumentId(), "completion",
                "Exhausted Textract completion retries (jobId=" + jobId + "); moved to Completion DLQ");
    }

    private void markDlq(String documentId, String queueType, String reason) {
        if (documentId == null || documentId.isBlank()) {
            return;
        }
        boolean updated = documentService.markMovedToDlq(documentId, reason);
        metricsService.recordDlqMessage(queueType, documentId);
        logger.error("Marked documentId={} in {} DLQ (dbUpdated={})", documentId, queueType, updated);
    }

    private String extractJobId(String rawPayload) {
        if (rawPayload == null || rawPayload.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            if (root != null && root.has("Message") && root.get("Message").isTextual()) {
                root = objectMapper.readTree(root.get("Message").asText());
            }
            if (root == null || !root.isObject()) {
                return null;
            }
            TextractNotification notification = objectMapper.treeToValue(root, TextractNotification.class);
            return notification != null ? notification.jobId() : null;
        } catch (Exception ex) {
            logger.warn("Unable to extract JobId from completion DLQ message: {}", ex.getMessage());
            return null;
        }
    }
}
