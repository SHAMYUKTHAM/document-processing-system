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
import com.documentprocessor.service.AuthService;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.worker.DocumentProcessingWorker;
import com.documentprocessor.worker.TextractResultHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.JobStatus;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase2ClassificationIntegrationTest {

    @TestConfiguration
    static class Phase2StubConfig {

        @Bean("stubOcrText")
        AtomicReference<String> stubOcrText() {
            return new AtomicReference<>("");
        }

        @Bean
        @Primary
        S3Service phase2StubS3Service(S3Client s3Client,
                                      S3Presigner s3Presigner,
                                      @Qualifier("stubOcrText") AtomicReference<String> ocrText) {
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
                    return ocrText.get().getBytes(StandardCharsets.UTF_8);
                }

                @Override
                public void deleteObject(String key) {
                }
            };
        }

        @Bean
        @Primary
        TextractService phase2StubTextractService(TextractClient textractClient,
                                                  @Qualifier("stubOcrText") AtomicReference<String> ocrText) {
            return new TextractService(textractClient, "us-east-1") {
                @Override
                public TextractResult extractTextFromImage(byte[] imageBytes, String mimeType) {
                    return new TextractResult(ocrText.get(), false, null);
                }

                @Override
                public String startDocumentTextDetectionFromS3(String bucket, String key) {
                    return "textract-job-phase2";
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
        DocumentProcessingWorker testDocumentProcessingWorker(
                DocumentRepository documentRepository,
                DocumentResultRepository documentResultRepository,
                S3Service s3Service,
                TextractService textractService,
                com.documentprocessor.service.DocumentService documentService) {
            return new DocumentProcessingWorker(
                    documentRepository, documentResultRepository, s3Service, textractService, documentService);
        }

        @Bean
        TextractResultHandler testTextractResultHandler(
                DocumentRepository documentRepository,
                DocumentResultRepository documentResultRepository,
                TextractService textractService,
                com.documentprocessor.service.DocumentService documentService) {
            return new TextractResultHandler(
                    documentRepository, documentResultRepository, textractService, documentService);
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
    private DocumentProcessingWorker documentProcessingWorker;

    @Autowired
    private TextractResultHandler textractResultHandler;

    @Autowired
    @Qualifier("stubOcrText")
    private AtomicReference<String> stubOcrText;

    private String customerToken;
    private String otherCustomerToken;

    @BeforeEach
    void setUp() {
        documentResultRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();

        customerToken = authService.register(
                new RegisterRequest("Alice", "alice.p2@test.com", "Password123!")).token();
        otherCustomerToken = authService.register(
                new RegisterRequest("Bob", "bob.p2@test.com", "Password123!")).token();
    }

    @Test
    void autoUploadClassifiesInvoiceAndExposesStatusAndResult() throws Exception {
        stubOcrText.set("""
                TAX INVOICE
                Invoice Number: INV-2026-100
                Invoice Date: 14-12-2026
                Bill To: DocFlow Systems
                Subtotal: 1000
                GST: 180
                Total Amount: 1180
                Payment Due: 21-12-2026
                """);

        String uploadRes = mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"doc1.png\",\"fileType\":\"image/png\",\"fileSize\":2048}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String docId = extractJsonField(uploadRes, "documentId");
        Document saved = documentRepository.findByDocumentId(docId).orElseThrow();
        assertEquals(DocumentType.AUTO, saved.getRequestedDocumentType());

        documentProcessingWorker.processDocument(
                new ProcessingEvent(docId, saved.getS3Bucket(), saved.getS3Key(), saved.getFileType()));

        mockMvc.perform(get("/api/v1/documents/" + docId + "/status")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.requestedDocumentType").value("AUTO"))
                .andExpect(jsonPath("$.detectedDocumentType").value("INVOICE"))
                .andExpect(jsonPath("$.requiresManualReview").value(false));

        mockMvc.perform(get("/api/v1/documents/" + docId + "/result")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentType").value("INVOICE"))
                .andExpect(jsonPath("$.detectedDocumentType").value("INVOICE"))
                .andExpect(jsonPath("$.requestedDocumentType").value("AUTO"))
                .andExpect(jsonPath("$.requiresManualReview").value(false))
                .andExpect(jsonPath("$.extractedData.invoiceNumber").value("INV-2026-100"))
                .andExpect(jsonPath("$.extractedText", containsString("INV-2026-100")));

        // Existing ownership check must block other users with 403 Forbidden
        mockMvc.perform(get("/api/v1/documents/" + docId + "/result")
                        .header("Authorization", "Bearer " + otherCustomerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Access denied"));
    }

    @Test
    void manualInvoiceWithMarksheetContentPreservesRequestedTypeAndFlagsConflict() throws Exception {
        stubOcrText.set("""
                STATEMENT OF MARKS
                Examination: Semester V
                Register Number: 22CS099
                Subject Code | Subject Name | Marks Obtained | Maximum Marks | Grade
                Total Marks: 440
                CGPA: 8.8
                """);

        String uploadRes = mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"wrong-upload.pdf\",\"fileType\":\"application/pdf\",\"fileSize\":4096,\"documentType\":\"INVOICE\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String docId = extractJsonField(uploadRes, "documentId");
        Document saved = documentRepository.findByDocumentId(docId).orElseThrow();

        documentProcessingWorker.processDocument(
                new ProcessingEvent(docId, saved.getS3Bucket(), saved.getS3Key(), saved.getFileType()));

        mockMvc.perform(get("/api/v1/documents/" + docId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.requestedDocumentType").value("INVOICE"))
                .andExpect(jsonPath("$.detectedDocumentType").value("MARKSHEET"))
                .andExpect(jsonPath("$.requiresManualReview").value(true))
                .andExpect(jsonPath("$.classificationReason", containsString("conflicts")));
    }

    @Test
    void reprocessingUpdatesExistingResultWithoutDuplicatesAndHandlesCompletionCallback() throws Exception {
        stubOcrText.set("""
                Professional Summary
                Experienced software architect
                Work Experience
                Technical Skills
                Projects
                Education
                Certifications
                """);

        String uploadRes = mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"resume.pdf\",\"fileType\":\"application/pdf\",\"fileSize\":1024}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String docId = extractJsonField(uploadRes, "documentId");
        Document doc = documentRepository.findByDocumentId(docId).orElseThrow();
        doc.setTextractJobId("job-async-999");
        doc.setStatus(Document.Status.PROCESSING);
        documentRepository.save(doc);

        textractResultHandler.handleTextractCompletion("{\"JobId\":\"job-async-999\"}");

        assertEquals(1, documentResultRepository.count());
        DocumentResult firstResult = documentResultRepository.findByDocumentId(doc.getId()).orElseThrow();
        assertEquals(DocumentType.RESUME, firstResult.getDocumentType());

        // Simulate reprocessing after a status reset (e.g. failed -> pending retry)
        Document reprocessDoc = documentRepository.findByDocumentId(docId).orElseThrow();
        reprocessDoc.setStatus(Document.Status.PENDING);
        documentRepository.save(reprocessDoc);

        stubOcrText.set("""
                TAX INVOICE
                Invoice Number: INV-999
                Invoice Date: 14-12-2026
                Bill To: Updated Client
                Subtotal: 500
                Total Amount: 590
                GST: 90
                """);

        documentProcessingWorker.processDocument(
                new ProcessingEvent(docId, reprocessDoc.getS3Bucket(), reprocessDoc.getS3Key(), reprocessDoc.getFileType()));

        assertEquals(1, documentResultRepository.count());
        DocumentResult updatedResult = documentResultRepository.findByDocumentId(doc.getId()).orElseThrow();
        assertEquals(firstResult.getId(), updatedResult.getId());
        assertEquals(DocumentType.INVOICE, updatedResult.getDocumentType());
        assertTrue(updatedResult.getExtractedText().contains("INV-999"));
    }

    private String extractJsonField(String json, String fieldName) {
        String marker = "\"" + fieldName + "\":\"";
        int start = json.indexOf(marker) + marker.length();
        int end = json.indexOf("\"", start);
        return json.substring(start, end);
    }
}
