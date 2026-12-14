package com.documentprocessor;

import com.documentprocessor.dto.ProcessingEvent;
import com.documentprocessor.dto.RegisterRequest;
import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;
import com.documentprocessor.entity.User;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.repository.UserRepository;
import com.documentprocessor.security.JwtService;
import com.documentprocessor.service.AuthService;
import com.documentprocessor.service.DocumentClassificationService;
import com.documentprocessor.service.DocumentService;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.service.extraction.StructuredExtractionService;
import com.documentprocessor.worker.DocumentProcessingWorker;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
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

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase3ExtractionIntegrationTest {

    @TestConfiguration
    static class Phase3StubConfig {

        @Bean("p3OcrText")
        AtomicReference<String> p3OcrText() {
            return new AtomicReference<>("");
        }

        @Bean("p3TextractCount")
        AtomicInteger p3TextractCount() {
            return new AtomicInteger(0);
        }

        @Bean
        @Primary
        S3Service p3StubS3Service(S3Client s3Client,
                                  S3Presigner s3Presigner,
                                  @Qualifier("p3OcrText") AtomicReference<String> ocrText) {
            return new S3Service(s3Client, s3Presigner, "test-bucket") {
                @Override
                public boolean objectExists(String key) {
                    return true;
                }

                @Override
                public byte[] getObjectBytes(String key) {
                    return ocrText.get().getBytes(StandardCharsets.UTF_8);
                }
            };
        }

        @Bean
        @Primary
        TextractService p3StubTextractService(TextractClient textractClient,
                                               @Qualifier("p3OcrText") AtomicReference<String> ocrText,
                                               @Qualifier("p3TextractCount") AtomicInteger textractCount) {
            return new TextractService(textractClient, "us-east-1") {
                @Override
                public TextractResult extractTextFromImage(byte[] imageBytes, String mimeType) {
                    textractCount.incrementAndGet();
                    try {
                        Thread.sleep(50);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return new TextractResult(ocrText.get(), false, null);
                }

                @Override
                public String startDocumentTextDetectionFromS3(String bucket, String key) {
                    textractCount.incrementAndGet();
                    return "p3-job-001";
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
        DocumentProcessingWorker p3TestWorker(DocumentRepository documentRepository,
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
    private DocumentProcessingWorker documentProcessingWorker;

    @Autowired
    private DocumentClassificationService classificationService;

    @Autowired
    private SqsTemplate sqsTemplate;

    @Autowired
    private S3Service s3Service;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    @Qualifier("p3OcrText")
    private AtomicReference<String> p3OcrText;

    @Autowired
    @Qualifier("p3TextractCount")
    private AtomicInteger p3TextractCount;

    private String aliceToken;
    private String bobToken;
    private String adminToken;
    private User alice;

    @BeforeEach
    void setUp() {
        documentResultRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();
        p3TextractCount.set(0);

        aliceToken = authService.register(new RegisterRequest("Alice", "alice.p3@test.com", "Password123!")).token();
        bobToken = authService.register(new RegisterRequest("Bob", "bob.p3@test.com", "Password123!")).token();
        alice = userRepository.findByEmail("alice.p3@test.com").orElseThrow();

        User admin = userRepository.save(User.builder()
                .name("Admin")
                .email("admin.p3@test.com")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .role(User.Role.ADMIN)
                .build());
        adminToken = jwtService.generateToken(admin);
    }

    @Test
    void persistsAndServesStructuredInvoiceResultAndRespectsAccessControl() throws Exception {
        p3OcrText.set("""
                CloudHost Inc
                GSTIN: 29AAAAA0000A1Z5
                TAX INVOICE
                Invoice Number: INV-P3-100
                Invoice Date: 2026-12-10
                Bill To:
                Acme Buyers Ltd
                Subtotal: $1000.00
                Tax Amount: $100.00
                Grand Total: $1100.00
                """);

        Document doc = createPendingDoc("DOC_P3_INV_1", "inv.pdf", "application/pdf");
        documentProcessingWorker.processDocument(
                new ProcessingEvent(doc.getDocumentId(), doc.getS3Bucket(), doc.getS3Key(), doc.getFileType()));

        // Owner access returns structured extraction payload
        mockMvc.perform(get("/api/v1/documents/DOC_P3_INV_1/result")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value("DOC_P3_INV_1"))
                .andExpect(jsonPath("$.detectedDocumentType").value("INVOICE"))
                .andExpect(jsonPath("$.extractionStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.schemaVersion").value("1.0"))
                .andExpect(jsonPath("$.extractedData.invoiceNumber").value("INV-P3-100"))
                .andExpect(jsonPath("$.extractedData.currency").value("USD"))
                .andExpect(jsonPath("$.extractedData.totalAmount").value(1100.00))
                .andExpect(jsonPath("$.extractedText", containsString("INV-P3-100")));

        // Admin endpoint access works
        mockMvc.perform(get("/api/v1/admin/documents/DOC_P3_INV_1/result")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.extractedData.invoiceNumber").value("INV-P3-100"));

        // Bob cannot access Alice's extracted data (403, zero leak)
        mockMvc.perform(get("/api/v1/documents/DOC_P3_INV_1/result")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden())
                .andExpect(content().string(not(containsString("INV-P3-100"))));
    }

    @Test
    void persistsAndServesStructuredResumeResult() throws Exception {
        p3OcrText.set("""
                Neha Kapoor
                neha.kapoor@example.com
                +1-415-555-0192
                Professional Summary
                Backend Java engineer building scalable cloud services.
                Technical Skills
                Java, Spring Boot, React, PostgreSQL
                Work Experience
                Software Engineer at FinTech Labs (2021 - Present)
                Designed payment reconciliation pipelines.
                Education
                B.Tech in Computer Science | Metro University | 2017 - 2021 | CGPA: 8.8
                """);

        Document doc = createPendingDoc("DOC_P3_RES_1", "cv.png", "image/png");
        documentProcessingWorker.processDocument(
                new ProcessingEvent(doc.getDocumentId(), doc.getS3Bucket(), doc.getS3Key(), doc.getFileType()));

        mockMvc.perform(get("/api/v1/documents/DOC_P3_RES_1/result")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detectedDocumentType").value("RESUME"))
                .andExpect(jsonPath("$.extractionStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.extractedData.candidateName").value("Neha Kapoor"))
                .andExpect(jsonPath("$.extractedData.email").value("neha.kapoor@example.com"))
                .andExpect(jsonPath("$.extractedData.programmingLanguages", hasItem("Java")));
    }

    @Test
    void persistsAndServesStructuredMarksheetResult() throws Exception {
        p3OcrText.set("""
                Tech Board University
                STATEMENT OF MARKS
                Student Name: Vikram Patel
                Register Number: 21CS5012
                Examination: B.Tech Final Examination
                Semester: VIII
                CS801 Cloud Security 85 100 A PASS
                CS802 Distributed Systems 90 100 A PASS
                Total Marks: 175 / 200
                Result: PASS
                """);

        Document doc = createPendingDoc("DOC_P3_MKS_1", "marks.pdf", "application/pdf");
        documentProcessingWorker.processDocument(
                new ProcessingEvent(doc.getDocumentId(), doc.getS3Bucket(), doc.getS3Key(), doc.getFileType()));

        mockMvc.perform(get("/api/v1/documents/DOC_P3_MKS_1/result")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detectedDocumentType").value("MARKSHEET"))
                .andExpect(jsonPath("$.extractionStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.extractedData.studentName").value("Vikram Patel"))
                .andExpect(jsonPath("$.extractedData.registerNumber").value("21CS5012"))
                .andExpect(jsonPath("$.extractedData.subjects", hasSize(2)))
                .andExpect(jsonPath("$.extractedData.percentage").value(87.50));
    }

    @Test
    void otherDocumentDoesNotReceiveStructuredSchema() throws Exception {
        p3OcrText.set("Random meeting notes discussing quarterly hiring goals and office supplies.");

        Document doc = createPendingDoc("DOC_P3_OTH_1", "notes.png", "image/png");
        documentProcessingWorker.processDocument(
                new ProcessingEvent(doc.getDocumentId(), doc.getS3Bucket(), doc.getS3Key(), doc.getFileType()));

        mockMvc.perform(get("/api/v1/documents/DOC_P3_OTH_1/result")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detectedDocumentType").value("OTHER"))
                .andExpect(jsonPath("$.extractionStatus").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.requiresManualReview").value(true))
                .andExpect(jsonPath("$.extractedData").isEmpty())
                .andExpect(jsonPath("$.extractedText", containsString("Random meeting notes")));
    }

    @Test
    void reprocessingUpdatesExistingResultAndConcurrentClaimProtectionHolds() throws Exception {
        p3OcrText.set("""
                Vendor One
                TAX INVOICE
                Invoice Number: INV-REPROC-1
                Invoice Date: 2026-12-01
                Grand Total: USD 100.00
                """);

        Document doc = createPendingDoc("DOC_P3_CONC_1", "conc.png", "image/png");
        ProcessingEvent event = new ProcessingEvent(doc.getDocumentId(), doc.getS3Bucket(), doc.getS3Key(), doc.getFileType());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        Callable<Void> run = () -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            documentProcessingWorker.processDocument(event);
            return null;
        };
        List<Future<Void>> futures = List.of(pool.submit(run), pool.submit(run));
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        for (Future<Void> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, p3TextractCount.get());
        assertEquals(1, documentResultRepository.count());

        // Reset to PENDING and reprocess with updated invoice
        Document saved = documentRepository.findByDocumentId("DOC_P3_CONC_1").orElseThrow();
        saved.setStatus(Document.Status.PENDING);
        documentRepository.saveAndFlush(saved);

        p3OcrText.set("""
                Vendor Two
                TAX INVOICE
                Invoice Number: INV-REPROC-2
                Invoice Date: 2026-12-05
                Grand Total: EUR 250.00
                """);
        documentProcessingWorker.processDocument(event);

        assertEquals(1, documentResultRepository.count());
        DocumentResult updated = documentResultRepository.findByDocumentId(saved.getId()).orElseThrow();
        assertTrue(updated.getExtractionMetadata().contains("INV-REPROC-2"));
        assertTrue(updated.getExtractedText().contains("INV-REPROC-2"));
    }

    @Test
    void extractionFailurePreservesOcrOutputAndMarksExtractionFailed() {
        com.documentprocessor.service.extraction.DocumentExtractor crashingExtractor =
                new com.documentprocessor.service.extraction.DocumentExtractor() {
                    @Override
                    public DocumentType supportedType() {
                        return DocumentType.INVOICE;
                    }

                    @Override
                    public ExtractionResult extract(String ocrText) {
                        throw new RuntimeException("Simulated extractor crash");
                    }
                };
        StructuredExtractionService failingExtraction =
                new StructuredExtractionService(List.of(crashingExtractor), objectMapper);

        DocumentService resilientService = new DocumentService(
                documentRepository, documentResultRepository, userRepository,
                s3Service, sqsTemplate, classificationService, failingExtraction, objectMapper
        );

        Document doc = createPendingDoc("DOC_P3_FAIL_EXT", "inv-err.pdf", "application/pdf");
        String ocr = """
                TAX INVOICE
                Invoice Number: INV-ERR-1
                Invoice Date: 2026-12-01
                Bill To: Client X
                Subtotal: 100
                Grand Total: 118
                """;

        var classification = resilientService.saveClassifiedResult(doc.getDocumentId(), ocr);

        assertTrue(classification.requiresManualReview());
        Document persisted = documentRepository.findByDocumentId("DOC_P3_FAIL_EXT").orElseThrow();
        assertEquals(Document.Status.COMPLETED, persisted.getStatus());

        DocumentResult result = documentResultRepository.findByDocumentId(persisted.getId()).orElseThrow();
        assertEquals(ExtractionStatus.FAILED, result.getExtractionStatus());
        assertEquals(ocr, result.getExtractedText());
    }

    private Document createPendingDoc(String docId, String fileName, String fileType) {
        return documentRepository.saveAndFlush(Document.builder()
                .documentId(docId)
                .user(alice)
                .fileName(fileName)
                .fileType(fileType)
                .fileSize(4096L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/" + docId + "/" + fileName)
                .status(Document.Status.PENDING)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());
    }
}
