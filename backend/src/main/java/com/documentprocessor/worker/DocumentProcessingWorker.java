package com.documentprocessor.worker;

import com.documentprocessor.dto.DocumentClassificationResult;
import com.documentprocessor.dto.ProcessingEvent;
import com.documentprocessor.entity.Document;
import com.documentprocessor.exception.TransientProcessingException;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.service.DocumentService;
import com.documentprocessor.service.ProcessingMetricsService;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.service.TextractService.TextractResult;
import com.documentprocessor.service.aws.S3EventParser;
import com.documentprocessor.service.aws.S3EventParser.ParsedQueuePayload;
import com.documentprocessor.service.aws.S3EventParser.PayloadKind;
import com.documentprocessor.service.aws.S3EventParser.S3ObjectNotification;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.textract.model.InvalidParameterException;
import software.amazon.awssdk.services.textract.model.JobStatus;
import software.amazon.awssdk.services.textract.model.TextractException;
import software.amazon.awssdk.services.textract.model.UnsupportedDocumentException;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Component
@ConditionalOnProperty(name = "app.aws.sqs.listener.enabled", havingValue = "true", matchIfMissing = true)
public class DocumentProcessingWorker {

    private static final Logger logger = LoggerFactory.getLogger(DocumentProcessingWorker.class);
    private static final Set<String> SUPPORTED_MIME_TYPES = Set.of(
            "application/pdf",
            "image/png",
            "image/jpeg",
            "image/jpg"
    );

    private final DocumentRepository documentRepository;
    private final S3Service s3Service;
    private final TextractService textractService;
    private final DocumentService documentService;
    private final S3EventParser s3EventParser;
    private final ProcessingMetricsService metricsService;

    @Value("${app.aws.s3.bucket:}")
    private String bucketName = "";

    @Value("${app.aws.s3.strict-validation:true}")
    private boolean strictValidation = true;

    @Value("${app.upload.max-file-size-bytes:52428800}")
    private long maxFileSizeBytes = 52_428_800L;

    public DocumentProcessingWorker(DocumentRepository documentRepository,
                                    DocumentResultRepository ignoredResultRepository,
                                    S3Service s3Service,
                                    TextractService textractService,
                                    DocumentService documentService) {
        this(documentRepository, s3Service, textractService, documentService);
    }

    public DocumentProcessingWorker(DocumentRepository documentRepository,
                                    S3Service s3Service,
                                    TextractService textractService,
                                    DocumentService documentService) {
        this(documentRepository, s3Service, textractService, documentService,
                new S3EventParser(new ObjectMapper()), Optional.empty());
    }

    @Autowired
    public DocumentProcessingWorker(DocumentRepository documentRepository,
                                    S3Service s3Service,
                                    TextractService textractService,
                                    DocumentService documentService,
                                    S3EventParser s3EventParser,
                                    Optional<ProcessingMetricsService> metricsService) {
        this.documentRepository = documentRepository;
        this.s3Service = s3Service;
        this.textractService = textractService;
        this.documentService = documentService;
        this.s3EventParser = s3EventParser != null ? s3EventParser : new S3EventParser(new ObjectMapper());
        this.metricsService = metricsService != null
                ? metricsService.orElseGet(ProcessingMetricsService::new)
                : new ProcessingMetricsService();
    }

    @SqsListener("${app.aws.sqs.processing-queue-url:}")
    public void onSqsMessage(String rawPayload) {
        ParsedQueuePayload parsed = s3EventParser.parse(rawPayload);
        if (parsed.kind() == PayloadKind.TEST_EVENT) {
            logger.info("Acknowledged S3 bucket notification test event");
            return;
        }
        if (parsed.kind() == PayloadKind.INVALID) {
            logger.warn("Rejected invalid upload queue payload: {}", parsed.errorReason());
            metricsService.recordUploadEventRejected("invalid_payload", "unknown");
            return;
        }
        if (parsed.kind() == PayloadKind.INTERNAL_EVENT) {
            processInternalEvent(parsed.internalEvent(), true);
            return;
        }
        for (S3ObjectNotification notification : parsed.s3Events()) {
            processS3Notification(notification, true);
        }
    }

    /**
     * Direct internal event entrypoint preserved for existing callers and tests.
     */
    public void processDocument(ProcessingEvent event) {
        processInternalEvent(event, false);
    }

    public void processS3Notification(S3ObjectNotification notification, boolean rethrowTransient) {
        if (notification == null || notification.eventName() == null || !notification.eventName().startsWith("ObjectCreated:")) {
            logger.debug("Ignored non-ObjectCreated S3 notification");
            return;
        }
        if (notification.s3Key() == null || notification.s3Key().isBlank()) {
            metricsService.recordUploadEventRejected("missing_object_key", "unknown");
            return;
        }
        if (bucketName != null && !bucketName.isBlank() && !bucketName.equals(notification.bucketName())) {
            logger.warn("Rejected S3 notification for unexpected bucket={} key={}",
                    notification.bucketName(), notification.s3Key());
            metricsService.recordUploadEventRejected("bucket_mismatch", notification.s3Key());
            return;
        }

        Document document = documentRepository.findByS3Key(notification.s3Key()).orElse(null);
        if (document == null) {
            logger.warn("Rejected S3 ObjectCreated event with no matching document record for key={}",
                    notification.s3Key());
            metricsService.recordUploadEventRejected("unknown_document", notification.s3Key());
            return;
        }
        if (document.getS3Bucket() != null && !document.getS3Bucket().isBlank()
                && !document.getS3Bucket().equals(notification.bucketName())) {
            logger.warn("Rejected S3 ObjectCreated event due to document bucket mismatch for documentId={}",
                    document.getDocumentId());
            metricsService.recordUploadEventRejected("document_bucket_mismatch", document.getDocumentId());
            return;
        }

        metricsService.recordUploadEventReceived("s3_event", document.getDocumentId());
        processValidatedDocument(
                document,
                notification.bucketName(),
                notification.s3Key(),
                document.getFileType(),
                notification.objectSize(),
                strictValidation,
                rethrowTransient
        );
    }

    private void processInternalEvent(ProcessingEvent event, boolean rethrowTransient) {
        if (event == null || event.documentId() == null || event.documentId().isBlank()) {
            logger.warn("Received invalid empty processing event");
            return;
        }

        Document document = documentRepository.findByDocumentId(event.documentId()).orElse(null);
        if (document == null) {
            logger.error("Document not found for internal event: {}", event.documentId());
            metricsService.recordUploadEventRejected("unknown_document", event.documentId());
            return;
        }

        String s3Bucket = (event.bucketName() != null && !event.bucketName().isBlank())
                ? event.bucketName()
                : document.getS3Bucket();
        String s3Key = (event.s3Key() != null && !event.s3Key().isBlank())
                ? event.s3Key()
                : document.getS3Key();

        if (strictValidation) {
            if (bucketName != null && !bucketName.isBlank()
                    && s3Bucket != null && !bucketName.equals(s3Bucket)) {
                logger.warn("Rejected internal event bucket mismatch for documentId={}", document.getDocumentId());
                metricsService.recordUploadEventRejected("bucket_mismatch", document.getDocumentId());
                return;
            }
            if (document.getS3Key() != null && s3Key != null && !document.getS3Key().equals(s3Key)) {
                logger.warn("Rejected internal event key mismatch for documentId={}", document.getDocumentId());
                metricsService.recordUploadEventRejected("key_mismatch", document.getDocumentId());
                return;
            }
        }

        metricsService.recordUploadEventReceived("internal_event", document.getDocumentId());
        String rawFileType = (event.fileType() != null && !event.fileType().isBlank())
                ? event.fileType()
                : document.getFileType();

        processValidatedDocument(
                document,
                s3Bucket,
                s3Key,
                rawFileType,
                null,
                strictValidation,
                rethrowTransient
        );
    }

    private void processValidatedDocument(Document document,
                                          String s3Bucket,
                                          String s3Key,
                                          String rawFileType,
                                          Long s3ReportedSize,
                                          boolean performS3Verification,
                                          boolean rethrowTransient) {
        String documentId = document.getDocumentId();
        if (document.getStatus() == Document.Status.COMPLETED) {
            logger.info("Skipping already COMPLETED document {}", documentId);
            return;
        }
        if (document.getStatus() == Document.Status.FAILED) {
            logger.info("Skipping FAILED document {} without retry claim", documentId);
            return;
        }

        boolean claimed = false;
        long startedAtNanos = System.nanoTime();
        try {
            claimed = documentService.claimForProcessing(documentId);
            if (!claimed) {
                logger.info("Document {} already claimed or not PENDING", documentId);
                return;
            }

            if (rawFileType == null || rawFileType.isBlank()) {
                throw new IllegalArgumentException("Missing fileType for document: " + documentId);
            }

            String normalizedFileType = rawFileType.trim().toLowerCase(Locale.ROOT);
            if (!SUPPORTED_MIME_TYPES.contains(normalizedFileType)) {
                throw new IllegalArgumentException("Unsupported file type for processing: " + rawFileType);
            }

            if (performS3Verification) {
                verifyUploadedObjectInS3(s3Bucket, s3Key, normalizedFileType, s3ReportedSize);
            }

            if ("application/pdf".equals(normalizedFileType)) {
                String jobId = textractService.startDocumentTextDetectionFromS3(s3Bucket, s3Key);
                documentService.attachTextractJobId(documentId, jobId);
                boolean asyncNotification = textractService.isAsyncNotificationConfigured();
                metricsService.recordTextractJobStarted(documentId, jobId, asyncNotification);

                if (asyncNotification) {
                    logger.info("Started async Textract job {} for document {}; awaiting SNS->SQS completion",
                            jobId, documentId);
                    return;
                }

                // Non-blocking fallback check when async notification channel is unconfigured (e.g., dev/local stubs).
                JobStatus jobStatus = textractService.getJobStatus(jobId);
                if (jobStatus == JobStatus.SUCCEEDED) {
                    TextractResult result = textractService.getDocumentTextDetectionResult(jobId);
                    completeDocument(documentId, result, startedAtNanos);
                } else if (jobStatus == JobStatus.FAILED) {
                    throw new RuntimeException("Textract job failed immediately for document: " + documentId);
                } else {
                    logger.info("Textract job {} still {} for document {}; completion handler will finalize",
                            jobId, jobStatus, documentId);
                }
                return;
            }

            byte[] fileContent = s3Service.getObjectBytes(s3Key);
            if (performS3Verification && !s3Service.verifyFileSignature(normalizedFileType, fileContent)) {
                throw new IllegalArgumentException("Uploaded file content signature does not match " + normalizedFileType);
            }
            TextractResult result = textractService.extractTextFromImage(fileContent, normalizedFileType);
            completeDocument(documentId, result, startedAtNanos);

        } catch (ObjectOptimisticLockingFailureException e) {
            logger.warn("Concurrent state update detected while processing document {}; skipping failure overwrite",
                    documentId, e);
        } catch (IllegalArgumentException | InvalidParameterException | UnsupportedDocumentException e) {
            logger.error("Permanent validation/document error for documentId={}: {}", documentId, e.getMessage());
            if (claimed) {
                documentService.markProcessingFailed(documentId, e.getMessage());
            }
            metricsService.recordDocumentFailure(documentId, false);
        } catch (S3Exception e) {
            boolean permanent = e.statusCode() == 400 || e.statusCode() == 403 || e.statusCode() == 404;
            handleWorkerFailure(documentId, claimed, e, !permanent, rethrowTransient);
        } catch (TextractException e) {
            boolean permanent = e.statusCode() >= 400 && e.statusCode() < 500 && e.statusCode() != 429;
            handleWorkerFailure(documentId, claimed, e, !permanent, rethrowTransient);
        } catch (SdkException e) {
            handleWorkerFailure(documentId, claimed, e, isTransientSdkException(e), rethrowTransient);
        } catch (Exception e) {
            handleWorkerFailure(documentId, claimed, e, hasTransientCause(e), rethrowTransient);
        }
    }

    private boolean isTransientSdkException(SdkException e) {
        if (e instanceof S3Exception s3e) {
            return s3e.statusCode() != 400 && s3e.statusCode() != 403 && s3e.statusCode() != 404;
        }
        if (e instanceof TextractException te) {
            return te.statusCode() == 429 || te.statusCode() < 400 || te.statusCode() >= 500;
        }
        return true;
    }

    private boolean hasTransientCause(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof TransientProcessingException) {
                return true;
            }
            if (cursor instanceof SdkException sdkEx) {
                return isTransientSdkException(sdkEx);
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private void verifyUploadedObjectInS3(String s3Bucket,
                                           String s3Key,
                                           String declaredMimeType,
                                           Long s3ReportedSize) {
        if (s3ReportedSize != null && (s3ReportedSize <= 0 || s3ReportedSize > maxFileSizeBytes)) {
            throw new IllegalArgumentException("Uploaded S3 object size exceeds allowed bounds");
        }
        HeadObjectResponse metadata = s3Service.getObjectMetadata(s3Key);
        if (metadata.contentLength() == null || metadata.contentLength() <= 0 || metadata.contentLength() > maxFileSizeBytes) {
            throw new IllegalArgumentException("Uploaded S3 object metadata size is invalid");
        }
        byte[] prefix = s3Service.readObjectPrefix(s3Key, 16);
        if (!s3Service.verifyFileSignature(declaredMimeType, prefix)) {
            throw new IllegalArgumentException(
                    "Uploaded S3 object signature does not match declared fileType " + declaredMimeType);
        }
    }

    private void completeDocument(String documentId, TextractResult result, long startedAtNanos) {
        DocumentClassificationResult classification =
                documentService.saveClassifiedResult(documentId, result.extractedText());
        long durationMs = (System.nanoTime() - startedAtNanos) / 1_000_000L;
        metricsService.recordDocumentProcessed(documentId, durationMs);
        logger.info("Document {} classified as {} (confidence={}, manualReview={})",
                documentId,
                classification.detectedDocumentType(),
                classification.classificationConfidence(),
                classification.requiresManualReview());
    }

    private void handleWorkerFailure(String documentId,
                                     boolean claimed,
                                     Exception e,
                                     boolean transientError,
                                     boolean rethrowTransient) {
        logger.error("Error processing document={} (transient={}): {}",
                documentId, transientError, e.getMessage());
        if (claimed) {
            boolean updated = transientError
                    ? documentService.markTransientFailure(documentId, e.getMessage())
                    : documentService.markProcessingFailed(documentId, e.getMessage());
            if (!updated) {
                logger.warn("Skipped marking document {} as FAILED because it is no longer PROCESSING", documentId);
            }
        }
        metricsService.recordDocumentFailure(documentId, transientError);
        if (transientError && rethrowTransient) {
            throw new TransientProcessingException("Transient failure processing document " + documentId, e);
        }
    }
}
