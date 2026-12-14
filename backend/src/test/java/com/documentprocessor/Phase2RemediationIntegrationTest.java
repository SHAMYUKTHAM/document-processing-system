package com.documentprocessor;

import com.documentprocessor.dto.ProcessingEvent;
import com.documentprocessor.dto.RegisterRequest;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.User;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.repository.UserRepository;
import com.documentprocessor.service.AdminService;
import com.documentprocessor.service.AuthService;
import com.documentprocessor.service.DocumentService;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.worker.DocumentProcessingWorker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.JobStatus;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2RemediationIntegrationTest {

    @TestConfiguration
    static class RemediationStubConfig {

        @Bean("remOcrText")
        AtomicReference<String> remOcrText() {
            return new AtomicReference<>("");
        }

        @Bean("s3GetBytesCount")
        AtomicInteger s3GetBytesCount() {
            return new AtomicInteger(0);
        }

        @Bean("textractInvokeCount")
        AtomicInteger textractInvokeCount() {
            return new AtomicInteger(0);
        }

        @Bean
        @Primary
        S3Service remStubS3Service(S3Client s3Client,
                                   S3Presigner s3Presigner,
                                   @Qualifier("remOcrText") AtomicReference<String> ocrText,
                                   @Qualifier("s3GetBytesCount") AtomicInteger s3GetBytesCount) {
            return new S3Service(s3Client, s3Presigner, "test-bucket") {
                @Override
                public String generatePresignedPutUrl(String key, String contentType, long contentLength) {
                    return "https://test-bucket.s3.amazonaws.com/" + key;
                }

                @Override
                public boolean objectExists(String key) {
                    return true;
                }

                @Override
                public byte[] getObjectBytes(String key) {
                    s3GetBytesCount.incrementAndGet();
                    return ocrText.get().getBytes(StandardCharsets.UTF_8);
                }

                @Override
                public void deleteObject(String key) {
                }
            };
        }

        @Bean
        @Primary
        TextractService remStubTextractService(TextractClient textractClient,
                                               @Qualifier("remOcrText") AtomicReference<String> ocrText,
                                               @Qualifier("textractInvokeCount") AtomicInteger textractInvokeCount) {
            return new TextractService(textractClient, "us-east-1") {
                @Override
                public TextractResult extractTextFromImage(byte[] imageBytes, String mimeType) {
                    textractInvokeCount.incrementAndGet();
                    try {
                        Thread.sleep(60);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return new TextractResult(ocrText.get(), false, null);
                }

                @Override
                public String startDocumentTextDetectionFromS3(String bucket, String key) {
                    textractInvokeCount.incrementAndGet();
                    return "rem-job-pdf-001";
                }

                @Override
                public JobStatus getJobStatus(String jobId) {
                    return JobStatus.SUCCEEDED;
                }

                @Override
                public TextractResult getDocumentTextDetectionResult(String jobId) {
                    return new TextractResult(ocrText.get(), true, jobId);
                }
            };
        }

        @Bean
        DocumentProcessingWorker remTestWorker(DocumentRepository documentRepository,
                                               S3Service s3Service,
                                               TextractService textractService,
                                               DocumentService documentService) {
            return new DocumentProcessingWorker(documentRepository, s3Service, textractService, documentService);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentResultRepository documentResultRepository;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private AdminService adminService;

    @Autowired
    private DocumentProcessingWorker documentProcessingWorker;

    @Autowired
    @Qualifier("remOcrText")
    private AtomicReference<String> remOcrText;

    @Autowired
    @Qualifier("s3GetBytesCount")
    private AtomicInteger s3GetBytesCount;

    @Autowired
    @Qualifier("textractInvokeCount")
    private AtomicInteger textractInvokeCount;

    private String aliceToken;
    private String bobToken;
    private User alice;

    @BeforeEach
    void setUp() {
        documentResultRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();
        s3GetBytesCount.set(0);
        textractInvokeCount.set(0);

        aliceToken = authService.register(new RegisterRequest("Alice", "alice.rem@test.com", "Password123!")).token();
        bobToken = authService.register(new RegisterRequest("Bob", "bob.rem@test.com", "Password123!")).token();
        alice = userRepository.findByEmail("alice.rem@test.com").orElseThrow();
    }

    @Test
    void concurrentWorkersProcessSameDocumentOnlyOnce() throws Exception {
        remOcrText.set("""
                TAX INVOICE
                Invoice Number: INV-CONC-1
                Invoice Date: 14-12-2026
                Bill To: Concurrent Test Ltd
                Subtotal: 500
                GST: 90
                Total Amount: 590
                """);

        Document doc = documentRepository.save(Document.builder()
                .documentId("DOC_CONC_001")
                .user(alice)
                .fileName("conc.png")
                .fileType("image/png")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_CONC_001/conc.png")
                .status(Document.Status.PENDING)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        ProcessingEvent event = new ProcessingEvent(
                doc.getDocumentId(), doc.getS3Bucket(), doc.getS3Key(), doc.getFileType());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Void> task = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            documentProcessingWorker.processDocument(event);
            return null;
        };

        List<Future<Void>> futures = List.of(pool.submit(task), pool.submit(task));
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<Void> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, textractInvokeCount.get(), "Only one worker should win the atomic PROCESSING claim");
        assertEquals(1, documentResultRepository.count(), "Must not create duplicate DocumentResult rows");

        Document updated = documentRepository.findByDocumentId("DOC_CONC_001").orElseThrow();
        assertEquals(Document.Status.COMPLETED, updated.getStatus());
        assertEquals(DocumentType.INVOICE, updated.getDetectedDocumentType());
    }

    @Test
    void completedDocumentCannotBeOverwrittenByLateProcessingFailure() {
        Document doc = documentRepository.save(Document.builder()
                .documentId("DOC_LATE_FAIL_001")
                .user(alice)
                .fileName("done.png")
                .fileType("image/png")
                .fileSize(512L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_LATE_FAIL_001/done.png")
                .status(Document.Status.PROCESSING)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentService.saveClassifiedResult(doc.getDocumentId(), """
                Professional Summary
                Work Experience
                Technical Skills
                Projects
                Certifications
                """);

        boolean markedFailed = documentService.markProcessingFailed(doc.getDocumentId(), "Late Textract timeout");
        assertFalse(markedFailed, "Completed document must never transition to FAILED");

        Document afterLateFailure = documentRepository.findByDocumentId(doc.getDocumentId()).orElseThrow();
        assertEquals(Document.Status.COMPLETED, afterLateFailure.getStatus());
        assertNull(afterLateFailure.getErrorMessage());
        assertEquals(DocumentType.RESUME, afterLateFailure.getDetectedDocumentType());
    }

    @Test
    void optimisticLockingDetectsConcurrentEntityModification() {
        documentRepository.saveAndFlush(Document.builder()
                .documentId("DOC_OPT_LOCK_001")
                .user(alice)
                .fileName("lock.pdf")
                .fileType("application/pdf")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_OPT_LOCK_001/lock.pdf")
                .status(Document.Status.PENDING)
                .uploadedAt(LocalDateTime.now())
                .build());

        Document copyA = documentRepository.findByDocumentId("DOC_OPT_LOCK_001").orElseThrow();
        Document copyB = documentRepository.findByDocumentId("DOC_OPT_LOCK_001").orElseThrow();

        copyA.setErrorMessage("update from A");
        documentRepository.saveAndFlush(copyA);

        copyB.setErrorMessage("stale update from B");
        assertThrows(ObjectOptimisticLockingFailureException.class,
                () -> documentRepository.saveAndFlush(copyB));
    }

    @Test
    void pdfProcessingAvoidsS3DownloadWhileImageProcessingDownloadsBytes() {
        remOcrText.set("""
                Statement of Marks
                Examination: Final Semester
                Register Number: 22CS010
                Subject Code Subject Name Marks Obtained Maximum Marks Total Marks CGPA 9.0
                """);

        Document pdfDoc = documentRepository.save(Document.builder()
                .documentId("DOC_PDF_OPT_001")
                .user(alice)
                .fileName("transcript.pdf")
                .fileType("application/pdf")
                .fileSize(10_000_000L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_PDF_OPT_001/transcript.pdf")
                .status(Document.Status.PENDING)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentProcessingWorker.processDocument(
                new ProcessingEvent(pdfDoc.getDocumentId(), pdfDoc.getS3Bucket(), pdfDoc.getS3Key(), pdfDoc.getFileType()));

        assertEquals(0, s3GetBytesCount.get(), "PDF processing must not download full PDF bytes into memory");
        Document completedPdf = documentRepository.findByDocumentId(pdfDoc.getDocumentId()).orElseThrow();
        assertEquals(Document.Status.COMPLETED, completedPdf.getStatus());
        assertEquals(DocumentType.MARKSHEET, completedPdf.getDetectedDocumentType());

        Document imageDoc = documentRepository.save(Document.builder()
                .documentId("DOC_IMG_OPT_001")
                .user(alice)
                .fileName("scan.png")
                .fileType("image/png")
                .fileSize(2048L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_IMG_OPT_001/scan.png")
                .status(Document.Status.PENDING)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentProcessingWorker.processDocument(
                new ProcessingEvent(imageDoc.getDocumentId(), imageDoc.getS3Bucket(), imageDoc.getS3Key(), imageDoc.getFileType()));

        assertEquals(1, s3GetBytesCount.get(), "Image processing must download image bytes once");
        Document completedImage = documentRepository.findByDocumentId(imageDoc.getDocumentId()).orElseThrow();
        assertEquals(Document.Status.COMPLETED, completedImage.getStatus());
    }

    @Test
    void nullAndUnsupportedFileTypeFailSafelyWithoutUncaughtException() {
        Document missingTypeDoc = documentRepository.save(Document.builder()
                .documentId("DOC_NULL_TYPE_001")
                .user(alice)
                .fileName("mystery")
                .fileType("   ")
                .fileSize(500L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_NULL_TYPE_001/mystery")
                .status(Document.Status.PENDING)
                .uploadedAt(LocalDateTime.now())
                .build());

        assertDoesNotThrow(() -> documentProcessingWorker.processDocument(
                new ProcessingEvent(missingTypeDoc.getDocumentId(), "test-bucket", "uploads/DOC_NULL_TYPE_001/mystery", null)));

        Document failedMissing = documentRepository.findByDocumentId("DOC_NULL_TYPE_001").orElseThrow();
        assertEquals(Document.Status.FAILED, failedMissing.getStatus());
        assertNotNull(failedMissing.getErrorMessage());
        assertTrue(failedMissing.getErrorMessage().contains("Missing fileType"));
    }

    @Test
    void adminRetryClearsStaleClassificationFieldsAndPreservesRequestedType() {
        Document failedDoc = documentRepository.save(Document.builder()
                .documentId("DOC_ADMIN_RETRY_001")
                .user(alice)
                .fileName("invoice.pdf")
                .fileType("application/pdf")
                .fileSize(2048L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_ADMIN_RETRY_001/invoice.pdf")
                .status(Document.Status.FAILED)
                .errorMessage("Previous transient failure")
                .textractJobId("old-job-1")
                .requestedDocumentType(DocumentType.INVOICE)
                .detectedDocumentType(DocumentType.MARKSHEET)
                .classificationConfidence(0.88)
                .processedAt(LocalDateTime.now())
                .retryCount(1)
                .uploadedAt(LocalDateTime.now())
                .build());

        adminService.retryDocument(failedDoc.getDocumentId());

        Document retried = documentRepository.findByDocumentId("DOC_ADMIN_RETRY_001").orElseThrow();
        assertEquals(Document.Status.PENDING, retried.getStatus());
        assertNull(retried.getErrorMessage());
        assertNull(retried.getTextractJobId());
        assertNull(retried.getProcessedAt());
        assertNull(retried.getDetectedDocumentType());
        assertNull(retried.getClassificationConfidence());
        assertEquals(2, retried.getRetryCount());
        assertEquals(DocumentType.INVOICE, retried.getRequestedDocumentType());
    }

    @Test
    void nonOwnerAccessReturns403AndUnauthenticatedReturns401() throws Exception {
        Document aliceDoc = documentRepository.save(Document.builder()
                .documentId("DOC_SEC_403_001")
                .user(alice)
                .fileName("secret-invoice.pdf")
                .fileType("application/pdf")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_SEC_403_001/secret-invoice.pdf")
                .status(Document.Status.COMPLETED)
                .requestedDocumentType(DocumentType.INVOICE)
                .detectedDocumentType(DocumentType.INVOICE)
                .classificationConfidence(0.95)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentResultRepository.save(DocumentResult.builder()
                .document(aliceDoc)
                .extractedText("Confidential Invoice Text")
                .documentType(DocumentType.INVOICE)
                .build());

        // Unauthenticated requests must receive HTTP 401
        mockMvc.perform(get("/api/v1/documents/DOC_SEC_403_001"))
                .andExpect(status().isUnauthorized());

        // Authenticated non-owner (Bob) must receive HTTP 403 with no leaked metadata
        mockMvc.perform(get("/api/v1/documents/DOC_SEC_403_001")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Access denied"))
                .andExpect(content().string(not(containsString("secret-invoice.pdf"))));

        mockMvc.perform(get("/api/v1/documents/DOC_SEC_403_001/status")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/documents/DOC_SEC_403_001/result")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden())
                .andExpect(content().string(not(containsString("Confidential Invoice Text"))));

        mockMvc.perform(get("/api/v1/documents/DOC_SEC_403_001/download")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/documents/DOC_SEC_403_001")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());
    }
}
