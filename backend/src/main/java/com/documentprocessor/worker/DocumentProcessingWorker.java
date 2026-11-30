package com.documentprocessor.worker;

import com.documentprocessor.dto.ProcessingEvent;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.service.TextractService.TextractResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.aws.messaging.handler.annotation.SqsListener;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.transfer.s3.S3TransferManager;
import software.amazon.awssdk.transfer.s3.progress.LoggingTransferListener;

import java.nio.ByteBuffer;
import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class DocumentProcessingWorker {

    private static final Logger logger = LoggerFactory.getLogger(DocumentProcessingWorker.class);

    private final DocumentRepository documentRepository;
    private final DocumentResultRepository documentResultRepository;
    private final S3Service s3Service;
    private final TextractService textractService;
    private final S3TransferManager s3TransferManager;

    @Value("${app.aws.s3.bucket}")
    private String bucketName;

    public DocumentProcessingWorker(DocumentRepository documentRepository,
                                     DocumentResultRepository documentResultRepository,
                                     S3Service s3Service,
                                     TextractService textractService,
                                     S3TransferManager s3TransferManager) {
        this.documentRepository = documentRepository;
        this.documentResultRepository = documentResultRepository;
        this.s3Service = s3Service;
        this.textractService = textractService;
        this.s3TransferManager = s3TransferManager;
    }

    @SqsListener(value = "${app.aws.sqs.processing-queue-url}",
                 containerFactory = "sqsTaskExecutor",
                 visibilityTimeout = "300s",
                 maxAttempts = 3)
    public void processDocument(ProcessingEvent event) {
        logger.info("Processing document: {}", event.documentId());

        try {
            Document document = documentRepository.findByDocumentId(event.documentId())
                    .orElse(null);

            if (document == null) {
                logger.error("Document not found: {}", event.documentId());
                return;
            }

            // Idempotency check - skip if already processed
            if (document.getStatus() == Document.Status.COMPLETED) {
                logger.info("Document already processed: {}", event.documentId());
                return;
            }

            // Check for FAILED status - don't retry automatically beyond DLQ
            if (document.getStatus() == Document.Status.FAILED) {
                logger.warn("Document failed, skipping: {}", event.documentId());
                return;
            }

            // Update status to PROCESSING
            document.setStatus(Document.Status.PROCESSING);
            document.setProcessedAt(LocalDateTime.now());
            documentRepository.save(document);

            logger.info("Document status updated to PROCESSING: {}", event.documentId());

            // Download file from S3
            byte[] fileContent = downloadFileFromS3(event.s3Key());

            // Determine file type and process accordingly
            String fileType = event.fileType().toLowerCase();
            TextractResult result;

            if (fileType.contains("pdf")) {
                // For PDFs, use async processing
                String jobId = textractService.startDocumentTextDetectionFromS3(
                        event.bucketName(), event.s3Key());
                document.setTextractJobId(jobId);
                documentRepository.save(document);
                logger.info("Started async Textract job for PDF: {}", jobId);

                // For MVP, we'll use a polling approach to wait for completion
                result = pollForTextractResult(jobId, event.documentId());
            } else {
                // For images (PNG, JPG), use synchronous processing
                result = textractService.extractTextFromImage(fileContent, fileType);
            }

            // Store the result
            DocumentResult documentResult = DocumentResult.builder()
                    .document(document)
                    .extractedText(result.extractedText())
                    .extractionMetadata("{}")
                    .build();

            documentResultRepository.save(documentResult);

            // Update document status to COMPLETED
            document.setStatus(Document.Status.COMPLETED);
            document.setErrorMessage(null);
            documentRepository.save(document);

            logger.info("Document successfully processed: {}", event.documentId());

        } catch (Exception e) {
            logger.error("Error processing document: " + event.documentId(), e);
            handleError(event.documentId(), e);
        }
    }

    private byte[] downloadFileFromS3(String s3Key) {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(s3Key)
                    .build();

            ResponseBytes<software.amazon.awssdk.services.s3.model.GetObjectResponse> responseBytes =
                    s3Service.s3Client().getObjectAsBytes(request);

            ByteBuffer byteBuffer = responseBytes.asByteArrayBuffer();
            return byteBuffer.array();
        } catch (Exception e) {
            logger.error("Failed to download file from S3: " + s3Key, e);
            throw new RuntimeException("Failed to download file from S3", e);
        }
    }

    private TextractResult pollForTextractResult(String jobId, String documentId) {
        int maxAttempts = 30;
        int attempt = 0;

        while (attempt < maxAttempts) {
            try {
                software.amazon.awssdk.services.textract.model.JobStatus status =
                        textractService.getJobStatus(jobId);

                if (status == software.amazon.awssdk.services.textract.model.JobStatus.COMPLETED) {
                    TextractResult result = textractService.getDocumentTextDetectionResult(jobId);
                    logger.info("Textract job completed for document: {}", documentId);
                    return result;
                } else if (status == software.amazon.awssdk.services.textract.model.JobStatus.FAILED) {
                    throw new RuntimeException("Textract job failed for document: " + documentId);
                }

                Thread.sleep(5000); // Wait 5 seconds between polls
                attempt++;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Interrupted while waiting for Textract result", e);
            }
        }

        throw new RuntimeException("Textract job timed out for document: " + documentId);
    }

    private void handleError(String documentId, Exception e) {
        Document document = documentRepository.findByDocumentId(documentId).orElse(null);
        if (document != null) {
            document.setStatus(Document.Status.FAILED);
            document.setErrorMessage(e.getMessage());
            documentRepository.save(document);

            // Store the failure in document_results as well
            if (documentResultRepository.existsByDocumentId(document.getId())) {
                DocumentResult result = documentResultRepository.findByDocumentId(document.getId()).get();
                result.setExtractedText("");
                documentResultRepository.save(result);
            }
        }
        logger.error("Document marked as FAILED: {}", documentId);
    }
}