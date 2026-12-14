package com.documentprocessor;

import com.documentprocessor.dto.LoginRequest;
import com.documentprocessor.dto.RegisterRequest;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.User;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.repository.UserRepository;
import com.documentprocessor.security.JwtService;
import com.documentprocessor.service.AuthService;
import com.documentprocessor.service.S3Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase1ValidationIntegrationTest {

    @TestConfiguration
    static class StubAwsConfig {
        @Bean
        @Primary
        S3Service stubS3Service(S3Client s3Client, S3Presigner s3Presigner) {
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
                public void deleteObject(String key) {
                    // no-op for unit/integration test
                }
            };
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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private String customerToken;
    private String otherCustomerToken;
    private String adminToken;
    private User customerUser;

    @BeforeEach
    void setUp() {
        documentResultRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();

        var customerAuth = authService.register(new RegisterRequest("Alice", "alice@test.com", "Password123!"));
        customerToken = customerAuth.token();
        customerUser = userRepository.findByEmail("alice@test.com").orElseThrow();

        var bobAuth = authService.register(new RegisterRequest("Bob", "bob@test.com", "Password123!"));
        otherCustomerToken = bobAuth.token();

        User admin = User.builder()
                .name("Admin")
                .email("admin@test.com")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .role(User.Role.ADMIN)
                .build();
        userRepository.save(admin);
        adminToken = jwtService.generateToken(admin);
    }

    @Test
    void uploadUrlDefaultsToAutoWhenDocumentTypeOmitted() throws Exception {
        String body = """
                {
                  "fileName": "legacy-upload.pdf",
                  "fileType": "application/pdf",
                  "fileSize": 102400
                }
                """;

        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").isNotEmpty())
                .andExpect(jsonPath("$.uploadUrl", containsString("uploads/")));

        mockMvc.perform(get("/api/v1/documents")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].requestedDocumentType").value("AUTO"))
                .andExpect(jsonPath("$.content[0].detectedDocumentType").value(nullValue()))
                .andExpect(jsonPath("$.content[0].classificationConfidence").value(nullValue()));
    }

    @Test
    void uploadUrlAcceptsSupportedDocumentTypesAndMimeTypes() throws Exception {
        String[][] cases = {
                {"invoice.pdf", "application/pdf", "INVOICE", "52428800"},
                {"resume.png", "image/png", "RESUME", "204800"},
                {"marksheet.jpg", "image/jpeg", "MARKSHEET", "512000"},
                {"marksheet2.jpg", "image/jpg", "MARKSHEET", "512000"}
        };

        for (String[] tc : cases) {
            String body = String.format(
                    "{\"fileName\":\"%s\",\"fileType\":\"%s\",\"fileSize\":%s,\"documentType\":\"%s\"}",
                    tc[0], tc[1], tc[3], tc[2]
            );

            mockMvc.perform(post("/api/v1/documents/upload-url")
                            .header("Authorization", "Bearer " + customerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.documentId").isNotEmpty());
        }
    }

    @Test
    void uploadUrlRejectsInvalidDocumentTypesMimeTypesAndOversizedFiles() throws Exception {
        String invalidEnum = """
                {
                  "fileName": "doc.pdf",
                  "fileType": "application/pdf",
                  "fileSize": 1024,
                  "documentType": "PASSPORT"
                }
                """;
        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidEnum))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("Invalid documentType")));

        String unsupportedMime = """
                {
                  "fileName": "notes.txt",
                  "fileType": "text/plain",
                  "fileSize": 1024,
                  "documentType": "INVOICE"
                }
                """;
        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unsupportedMime))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("Unsupported file type")));

        String oversized = """
                {
                  "fileName": "huge.pdf",
                  "fileType": "application/pdf",
                  "fileSize": 52428801,
                  "documentType": "INVOICE"
                }
                """;
        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversized))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("exceeds maximum allowed limit")));

        String otherType = """
                {
                  "fileName": "other.pdf",
                  "fileType": "application/pdf",
                  "fileSize": 1024,
                  "documentType": "OTHER"
                }
                """;
        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(otherType))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("Invalid documentType")));
    }

    @Test
    void listingSupportsDocumentTypeFilterAndPreservesIsolation() throws Exception {
        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"alice-inv.pdf\",\"fileType\":\"application/pdf\",\"fileSize\":1000,\"documentType\":\"INVOICE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"alice-cv.pdf\",\"fileType\":\"application/pdf\",\"fileSize\":1000,\"documentType\":\"RESUME\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + otherCustomerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"bob-inv.pdf\",\"fileType\":\"application/pdf\",\"fileSize\":1000,\"documentType\":\"INVOICE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/documents?documentType=INVOICE")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fileName").value("alice-inv.pdf"));

        mockMvc.perform(get("/api/v1/admin/documents?documentType=INVOICE")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/v1/admin/documents?documentType=INVOICE")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void legacyDocumentAndJsonMetadataRemainReadable() throws Exception {
        Document legacyDoc = Document.builder()
                .documentId("DOC_LEGACY_001")
                .user(customerUser)
                .fileName("old-scan.pdf")
                .fileType("application/pdf")
                .fileSize(2048L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_LEGACY_001/old-scan.pdf")
                .status(Document.Status.COMPLETED)
                .uploadedAt(LocalDateTime.now())
                .build();
        documentRepository.save(legacyDoc);

        DocumentResult legacyResult = DocumentResult.builder()
                .document(legacyDoc)
                .extractedText("Total Amount $100")
                .extractionMetadata("{\"source\":\"legacy\"}")
                .build();
        documentResultRepository.save(legacyResult);

        var loginAuth = authService.login(new LoginRequest("alice@test.com", "Password123!"));
        mockMvc.perform(get("/api/v1/documents/DOC_LEGACY_001")
                        .header("Authorization", "Bearer " + loginAuth.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedDocumentType").value("AUTO"));

        mockMvc.perform(get("/api/v1/documents/DOC_LEGACY_001/result")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.extractedText").value("Total Amount $100"))
                .andExpect(jsonPath("$.extractionMetadata", containsString("legacy")))
                .andExpect(jsonPath("$.documentType").value("OTHER"))
                .andExpect(jsonPath("$.schemaVersion").value("1.0"));
    }
}
