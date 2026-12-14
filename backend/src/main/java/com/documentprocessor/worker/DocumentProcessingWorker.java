package com.documentprocessor.worker;

import com.documentprocessor.dto.DocumentClassificationResult;
import com.documentprocessor.dto.ProcessingEvent;
import com.documentprocessor.entity.Document;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.service.DocumentService;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.service.TextractService.TextractResult;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
@ConditionalOnProperty(name = "app.aws.sqs.listener.enabled", havingValue = "true", matchIfMissing = true)
public class DocumentProcessingWorker {

    private static final Logger logger = LoggerFactory.getLogger(DocumentProcessingWorker.class);

    private final DocumentRepository documentRepository;
    private final S3Service s3Service;
    private final TextractService textractService;
    private final DocumentService documentService;

    @Value("${app.aws.s3.bucket:}")
    private String bucketName;

    public DocumentProcessingWorker(DocumentRepository documentRepository,
                                    DocumentResultRepository ignoredResultRepository,
                                    S3Service s3Service,
                                    TextractService textractService,
                                    DocumentService documentService) {
        this(documentRepository, s3Service, textractService, documentService);
    }

    @Autowired
    public DocumentProcessingWorker(DocumentRepository documentRepository,
                                    S3Service s3Service,
                                    TextractService textractService,
                                    DocumentService documentService) {
        this.documentRepository = documentRepository;
        this.s3Service = s3Service;
        this.textractService = textractService;
        this.documentService = documentService;
    }

    @SqsListener("${app.aws.sqs.processing-queue-url:}")
    public void processDocument(ProcessingEvent event) {
        if (event == null || event.documentId() == null || event.documentId().isBlank()) {
            logger.warn("Received invalid empty processing event");
            return;
        }

        logger.info("Processing document: {}", event.documentId());

        boolean claimed = false;
        try {
            Document document = documentRepository.findByDocumentId(event.documentId())
                    .orElse(null);

            if (document == null) {
                logger.error("Document not found: {}", event.documentId());
                return;
            }

            if (document.getStatus() == Document.Status.COMPLETED) {
                logger.info("Document already processed: {}", event.documentId());
                return;
            }

            if (document.getStatus() == Document.Status.FAILED) {
                logger.warn("Document failed, skipping: {}", event.documentId());
                return;
            }

            claimed = documentService.claimForProcessing(event.documentId());
            if (!claimed) {
                logger.info("Document already claimed or not in PENDING state: {}", event.documentId());
                return;
            }

            logger.info("Document status atomically claimed as PROCESSING: {}", event.documentId());

            String rawFileType = (event.fileType() != null && !event.fileType().isBlank())
                    ? event.fileType()
                    : document.getFileType();

            if (rawFileType == null || rawFileType.isBlank()) {
                throw new IllegalArgumentException("Missing fileType for document: " + event.documentId());
            }

            String normalizedFileType = rawFileType.trim().toLowerCase(Locale.ROOT);
            String s3Key = (event.s3Key() != null && !event.s3Key().isBlank())
                    ? event.s3Key()
                    : document.getS3Key();
            String s3Bucket = (event.bucketName() != null && !event.bucketName().isBlank())
                    ? event.bucketName()
                    : document.getS3Bucket();

            TextractResult result;
            if (normalizedFileType.contains("pdf")) {
                String jobId = textractService.startDocumentTextDetectionFromS3(s3Bucket, s3Key);
                documentService.attachTextractJobId(event.documentId(), jobId);
                logger.info("Started async Textract job for PDF: {}", jobId);

                result = pollForTextractResult(jobId, event.documentId());
            } else if (normalizedFileType.startsWith("image/")) {
                byte[] fileContent = s3Service.getObjectBytes(s3Key);
                result = textractService.extractTextFromImage(fileContent, normalizedFileType);
            } else {
                throw new IllegalArgumentException("Unsupported file type for processing: " + rawFileType);
            }

            DocumentClassificationResult classification =
                    documentService.saveClassifiedResult(event.documentId(), result.extractedText());

            logger.info("Document {} classified as {} (confidence={}, manualReview={})",
                    event.documentId(),
                    classification.detectedDocumentType(),
                    classification.classificationConfidence(),
                    classification.requiresManualReview());

        } catch (ObjectOptimisticLockingFailureException e) {
            logger.warn("Concurrent state update detected while processing document {}; skipping failure overwrite",
                    event.documentId(), e);
        } catch (Exception e) {
            logger.error("Error processing document: " + event.documentId(), e);
            if (claimed) {
                handleError(event.documentId(), e);
            }
        }
    }

    private TextractResult pollForTextractResult(String jobId, String documentId) {
        int maxAttempts = 30;
        int attempt = 0;

        while (attempt < maxAttempts) {
            try {
                software.amazon.awssdk.services.textract.model.JobStatus status =
                        textractService.getJobStatus(jobId);

                if (status == software.amazon.awssdk.services.textract.model.JobStatus.SUCCEEDED) {
                    TextractResult result = textractService.getDocumentTextDetectionResult(jobId);
                    logger.info("Textract job completed for document: {}", documentId);
                    return result;
                } else if (status == software.amazon.awssdk.services.textract.model.JobStatus.FAILED) {
                    throw new RuntimeException("Textract job failed for document: " + documentId);
                }

                Thread.sleep(5000);
                attempt++;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Interrupted while waiting for Textract result", e);
            }
        }

        throw new RuntimeException("Textract job timed out for document: " + documentId);
    }

    private void handleError(String documentId, Exception e) {
        boolean updated = documentService.markProcessingFailed(documentId, e.getMessage());
        if (updated) {
            logger.error("Document marked as FAILED: {}", documentId);
        } else {
            logger.warn("Skipped marking document {} as FAILED because it is no longer PROCESSING", documentId);
        }
    }
}
