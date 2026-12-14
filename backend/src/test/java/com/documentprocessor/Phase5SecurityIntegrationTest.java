package com.documentprocessor;

import com.documentprocessor.dto.RegisterRequest;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;
import com.documentprocessor.entity.User;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.repository.UserRepository;
import com.documentprocessor.security.JwtService;
import com.documentprocessor.security.RateLimitFilter;
import com.documentprocessor.service.AuthService;
import com.documentprocessor.service.S3Service;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase5SecurityIntegrationTest {

    @TestConfiguration
    static class Phase5StubConfig {
        @Bean
        @Primary
        S3Service p5StubS3Service(S3Client s3Client, S3Presigner s3Presigner) {
            return new S3Service(s3Client, s3Presigner, "test-bucket") {
                @Override
                public String generatePresignedPutUrl(String key, String contentType, long contentLength) {
                    return "https://test-bucket.s3.amazonaws.com/" + key + "?X-Amz-Expires=900";
                }

                @Override
                public String generatePresignedDownloadUrl(String key) {
                    return "https://test-bucket.s3.amazonaws.com/" + key + "?X-Amz-Expires=900";
                }

                @Override
                public boolean objectExists(String key) {
                    return true;
                }

                @Override
                public void deleteObject(String key) {
                    // no-op stub
                }
            };
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentResultRepository documentResultRepository;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private User alice;
    private User bob;
    private String aliceToken;
    private String bobToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        rateLimitFilter.resetBucketsForTesting();
        documentResultRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();

        aliceToken = authService.register(new RegisterRequest("Alice One", "alice.p5@test.com", "StrongPass123!")).token();
        bobToken = authService.register(new RegisterRequest("Bob Two", "bob.p5@test.com", "StrongPass123!")).token();
        authService.register(new RegisterRequest("Admin User", "admin.p5@test.com", "StrongPass123!"));

        alice = userRepository.findByEmail("alice.p5@test.com").orElseThrow();
        bob = userRepository.findByEmail("bob.p5@test.com").orElseThrow();
        User admin = userRepository.findByEmail("admin.p5@test.com").orElseThrow();
        admin.setRole(User.Role.ADMIN);
        userRepository.save(admin);
        adminToken = jwtService.generateToken(admin);
    }

    @AfterEach
    void restoreRateLimitDefaults() {
        ReflectionTestUtils.setField(rateLimitFilter, "authRequestsPerMinute", 200);
        rateLimitFilter.resetBucketsForTesting();
    }

    @Test
    void authenticationHandlesHashingDuplicateEmailAndUniformLoginErrors() throws Exception {
        assertNotEquals("StrongPass123!", alice.getPasswordHash());
        assertTrue(alice.getPasswordHash().startsWith("$2"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Dup","email":"ALICE.P5@test.com","password":"StrongPass123!"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Email already registered"));

        // Unknown email vs wrong password return identical 401 message (no account enumeration)
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@test.com","password":"WrongPassword!"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid credentials or expired session"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"alice.p5@test.com","password":"WrongPassword!"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid credentials or expired session"));

        // /api/v1/auth/me requires valid authentication
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice.p5@test.com"));
    }

    @Test
    void invalidAndExpiredJwtsAreRejectedWith401() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String expiredToken = Jwts.builder()
                .subject("alice.p5@test.com")
                .claim("userId", alice.getId())
                .claim("role", "CUSTOMER")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(key)
                .compact();

        String tamperedToken = aliceToken.substring(0, aliceToken.length() - 4) + "zzzz";

        mockMvc.perform(get("/api/v1/documents")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/documents")
                        .header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crossUserAccessAndAdminRbacAreStrictlyEnforced() throws Exception {
        Document aliceDoc = documentRepository.save(Document.builder()
                .documentId("DOC_P5_ALICE_1")
                .user(alice)
                .fileName("secret-invoice.pdf")
                .fileType("application/pdf")
                .fileSize(4096L)
                .s3Bucket("test-bucket")
                .s3Key("uploads/DOC_P5_ALICE_1/secret-invoice.pdf")
                .status(Document.Status.COMPLETED)
                .requestedDocumentType(DocumentType.INVOICE)
                .detectedDocumentType(DocumentType.INVOICE)
                .classificationConfidence(0.95)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentResultRepository.save(DocumentResult.builder()
                .document(aliceDoc)
                .extractedText("Confidential salary and invoice details")
                .documentType(DocumentType.INVOICE)
                .schemaVersion("1.0")
                .extractionStatus(ExtractionStatus.COMPLETED)
                .extractionMetadata("{}")
                .build());

        // Bob (CUSTOMER) is forbidden across all of Alice's document endpoints
        mockMvc.perform(get("/api/v1/documents/DOC_P5_ALICE_1")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/documents/DOC_P5_ALICE_1/download")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/documents/DOC_P5_ALICE_1/result")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/documents/DOC_P5_ALICE_1")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Alice retains access to her own document and download presigned URL
        mockMvc.perform(get("/api/v1/documents/DOC_P5_ALICE_1/download")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.downloadUrl").value(containsString("X-Amz-Expires")));

        // CUSTOMER cannot access ADMIN endpoints; ADMIN can
        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/documents")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].extractionStatus").value("COMPLETED"));
    }

    @Test
    void blocksPathTraversalFilenamesInvalidIdsAndMissingResourcesSafely() throws Exception {
        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"../../etc/passwd.pdf","fileType":"application/pdf","fileSize":1024}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("invalid path characters")));

        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":".hidden.pdf","fileType":"application/pdf","fileSize":1024}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/documents/NON_EXISTENT_DOC_999")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Document not found"));

        // Invalid path characters in documentId rejected at validation layer
        mockMvc.perform(get("/api/v1/documents/bad$id!value")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", not(containsString("Hibernate"))));

        // Out-of-bounds pagination clamped safely
        mockMvc.perform(get("/api/v1/documents?page=-2&size=5000")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void enforcesSecurityHeadersCorsAndAuthRateLimiting() throws Exception {
        mockMvc.perform(get("/api/v1/health")
                        .header("Origin", "http://localhost:5173"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(get("/api/v1/health")
                        .header("Origin", "https://malicious.example.com"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));

        ReflectionTestUtils.setField(rateLimitFilter, "authRequestsPerMinute", 2);
        rateLimitFilter.resetBucketsForTesting();

        String badLogin = """
                {"email":"alice.p5@test.com","password":"WrongPassword!"}
                """;
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error").value("Too many requests. Please try again later."));
    }
}
