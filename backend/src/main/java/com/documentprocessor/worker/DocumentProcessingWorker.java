package com.documentprocessor.worker;

import com.documentprocessor.dto.ProcessingEvent;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.service.TextractService.TextractResult;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@ConditionalOnProperty(name = "app.aws.sqs.listener.enabled", havingValue = "true", matchIfMissing = true)
public class DocumentProcessingWorker {

    private static final Logger logger = LoggerFactory.getLogger(DocumentProcessingWorker.class);

    private final DocumentRepository documentRepository;
    private final DocumentResultRepository documentResultRepository;
    private final S3Service s3Service;
    private final TextractService textractService;

    @Value("${app.aws.s3.bucket}")
    private String bucketName;

    public DocumentProcessingWorker(DocumentRepository documentRepository,
                                    DocumentResultRepository documentResultRepository,
                                    S3Service s3Service,
                                    TextractService textractService) {
        this.documentRepository = documentRepository;
        this.documentResultRepository = documentResultRepository;
        this.s3Service = s3Service;
        this.textractService = textractService;
    }

    @SqsListener("${app.aws.sqs.processing-queue-url:}")
    public void processDocument(ProcessingEvent event) {
        logger.info("Processing document: {}", event.documentId());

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

            document.setStatus(Document.Status.PROCESSING);
            document.setProcessedAt(LocalDateTime.now());
            documentRepository.save(document);

            logger.info("Document status updated to PROCESSING: {}", event.documentId());

            byte[] fileContent = s3Service.getObjectBytes(event.s3Key());

            String fileType = event.fileType().toLowerCase();
            TextractResult result;

            if (fileType.contains("pdf")) {
                String jobId = textractService.startDocumentTextDetectionFromS3(
                        event.bucketName(), event.s3Key());
                document.setTextractJobId(jobId);
                documentRepository.save(document);
                logger.info("Started async Textract job for PDF: {}", jobId);

                result = pollForTextractResult(jobId, event.documentId());
            } else {
                result = textractService.extractTextFromImage(fileContent, fileType);
            }

            DocumentResult documentResult = DocumentResult.builder()
                    .document(document)
                    .extractedText(result.extractedText())
                    .extractionMetadata("{}")
                    .build();

            documentResultRepository.save(documentResult);

            document.setStatus(Document.Status.COMPLETED);
            document.setErrorMessage(null);
            documentRepository.save(document);

            logger.info("Document successfully processed: {}", event.documentId());

        } catch (Exception e) {
            logger.error("Error processing document: " + event.documentId(), e);
            handleError(event.documentId(), e);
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
        Document document = documentRepository.findByDocumentId(documentId).orElse(null);
        if (document != null) {
            document.setStatus(Document.Status.FAILED);
            document.setErrorMessage(e.getMessage());
            documentRepository.save(document);
        }
        logger.error("Document marked as FAILED: {}", documentId);
    }
}
