package com.documentprocessor;

import com.documentprocessor.config.ProductionConfigValidator;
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
import com.documentprocessor.service.ProcessingMetricsService;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.worker.DocumentProcessingWorker;
import com.documentprocessor.worker.TextractResultHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.Block;
import software.amazon.awssdk.services.textract.model.BlockType;
import software.amazon.awssdk.services.textract.model.GetDocumentTextDetectionRequest;
import software.amazon.awssdk.services.textract.model.GetDocumentTextDetectionResponse;
import software.amazon.awssdk.services.textract.model.JobStatus;
import software.amazon.awssdk.services.textract.model.StartDocumentTextDetectionRequest;
import software.amazon.awssdk.services.textract.model.StartDocumentTextDetectionResponse;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "app.aws.s3.strict-validation=true",
        "app.aws.sns.textract-topic-arn=arn:aws:sns:us-east-1:111122223333:docflow-textract-test",
        "app.aws.textract.notification-role-arn=arn:aws:iam::111122223333:role/DocFlowTextractNotifyRole",
        "app.aws.sqs.processing-queue-url=https://sqs.us-east-1.amazonaws.com/111122223333/upload-test",
        "app.aws.sqs.listener.enabled=true",
        "spring.cloud.aws.sqs.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase4EventPipelineIntegrationTest {

    @TestConfiguration
    static class Phase4PipelineStubConfig {

        @Bean("p4PrefixBytes")
        AtomicReference<byte[]> p4PrefixBytes() {
            return new AtomicReference<>("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII));
        }

        @Bean("p4HeadSize")
        AtomicReference<Long> p4HeadSize() {
            return new AtomicReference<>(2048L);
        }

        @Bean("p4StartRequestCapture")
        AtomicReference<StartDocumentTextDetectionRequest> p4StartRequestCapture() {
            return new AtomicReference<>();
        }

        @Bean("p4GetCalls")
        AtomicInteger p4GetCalls() {
            return new AtomicInteger(0);
        }

        @Bean("p4SqsSendCalls")
        AtomicInteger p4SqsSendCalls() {
            return new AtomicInteger(0);
        }

        @Bean
        @Primary
        SqsTemplate p4StubSqsTemplate(@Qualifier("p4SqsSendCalls") AtomicInteger sqsSendCalls) {
            SqsAsyncClient fakeSqs = (SqsAsyncClient) Proxy.newProxyInstance(
                    SqsAsyncClient.class.getClassLoader(),
                    new Class<?>[]{SqsAsyncClient.class},
                    (proxy, method, args) -> {
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        if ("equals".equals(method.getName())) return proxy == (args != null && args.length > 0 ? args[0] : null);
                        if ("toString".equals(method.getName())) return "StubSqsAsyncClient";
                        if ("getQueueUrl".equals(method.getName())) {
                            return CompletableFuture.completedFuture(
                                    GetQueueUrlResponse.builder().queueUrl("https://sqs.us-east-1.amazonaws.com/111122223333/upload-test").build());
                        }
                        if ("sendMessage".equals(method.getName())) {
                            sqsSendCalls.incrementAndGet();
                            return CompletableFuture.completedFuture(
                                    SendMessageResponse.builder().messageId(java.util.UUID.randomUUID().toString()).build());
                        }
                        if ("serviceName".equals(method.getName())) {
                            return "sqs";
                        }
                        return null;
                    }
            );
            return SqsTemplate.newTemplate(fakeSqs);
        }

        @Bean
        @Primary
        S3Service p4StubS3Service(S3Client s3Client,
                                  S3Presigner s3Presigner,
                                  @Qualifier("p4PrefixBytes") AtomicReference<byte[]> prefixBytes,
                                  @Qualifier("p4HeadSize") AtomicReference<Long> headSize) {
            return new S3Service(s3Client, s3Presigner, "test-bucket") {
                @Override
                public boolean objectExists(String key) {
                    return true;
                }

                @Override
                public HeadObjectResponse getObjectMetadata(String key) {
                    return HeadObjectResponse.builder()
                            .contentLength(headSize.get())
                            .contentType("application/pdf")
                            .build();
                }

                @Override
                public byte[] readObjectPrefix(String key, int maxBytes) {
                    return prefixBytes.get();
                }

                @Override
                public byte[] getObjectBytes(String key) {
                    return prefixBytes.get();
                }
            };
        }

        @Bean
        @Primary
        TextractClient p4StubTextractClient(@Qualifier("p4StartRequestCapture") AtomicReference<StartDocumentTextDetectionRequest> capture,
                                            @Qualifier("p4GetCalls") AtomicInteger getCalls) {
            return (TextractClient) Proxy.newProxyInstance(
                    TextractClient.class.getClassLoader(),
                    new Class<?>[]{TextractClient.class},
                    (proxy, method, args) -> {
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        if ("equals".equals(method.getName())) return proxy == (args != null && args.length > 0 ? args[0] : null);
                        if ("toString".equals(method.getName())) return "StubTextractClient";
                        if ("startDocumentTextDetection".equals(method.getName()) && args != null && args.length > 0) {
                            capture.set((StartDocumentTextDetectionRequest) args[0]);
                            return StartDocumentTextDetectionResponse.builder()
                                    .jobId("textract-async-job-401")
                                    .build();
                        }
                        if ("getDocumentTextDetection".equals(method.getName()) && args != null && args.length > 0) {
                            GetDocumentTextDetectionRequest req = (GetDocumentTextDetectionRequest) args[0];
                            getCalls.incrementAndGet();
                            if (req.nextToken() == null) {
                                return GetDocumentTextDetectionResponse.builder()
                                        .jobStatus(JobStatus.SUCCEEDED)
                                        .blocks(
                                                Block.builder().blockType(BlockType.LINE).text("TAX INVOICE").build(),
                                                Block.builder().blockType(BlockType.LINE).text("Invoice Number: INV-P4-778").build(),
                                                Block.builder().blockType(BlockType.LINE).text("Invoice Date: 2026-12-14").build()
                                        )
                                        .nextToken("page-2-token")
                                        .build();
                            }
                            return GetDocumentTextDetectionResponse.builder()
                                    .jobStatus(JobStatus.SUCCEEDED)
                                    .blocks(
                                            Block.builder().blockType(BlockType.LINE).text("Bill To: DocFlow Cloud Inc").build(),
                                            Block.builder().blockType(BlockType.LINE).text("Subtotal: $100.00").build(),
                                            Block.builder().blockType(BlockType.LINE).text("Tax: $18.00").build(),
                                            Block.builder().blockType(BlockType.LINE).text("Grand Total: $118.00").build()
                                    )
                                    .nextToken(null)
                                    .build();
                        }
                        if ("serviceName".equals(method.getName())) {
                            return "textract";
                        }
                        return null;
                    }
            );
        }

        @Bean
        @Primary
        TextractService p4RealTextractService(TextractClient textractClient,
                                              @Value("${app.aws.sns.textract-topic-arn:}") String snsTopicArn,
                                              @Value("${app.aws.textract.notification-role-arn:}") String roleArn) {
            return new TextractService(textractClient, "us-east-1", snsTopicArn, roleArn);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentResultRepository documentResultRepository;

    @Autowired
    private DocumentProcessingWorker worker;

    @Autowired
    private TextractResultHandler resultHandler;

    @Autowired
    private ProcessingMetricsService metricsService;

    @Autowired
    @Qualifier("p4SqsSendCalls")
    private AtomicInteger sqsSendCalls;

    @Autowired
    @Qualifier("p4PrefixBytes")
    private AtomicReference<byte[]> p4PrefixBytes;

    @Autowired
    @Qualifier("p4HeadSize")
    private AtomicReference<Long> p4HeadSize;

    @Autowired
    @Qualifier("p4StartRequestCapture")
    private AtomicReference<StartDocumentTextDetectionRequest> p4StartRequestCapture;

    @Autowired
    @Qualifier("p4GetCalls")
    private AtomicInteger p4GetCalls;

    private User customer;
    private String customerToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        documentResultRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();
        p4PrefixBytes.set("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII));
        p4HeadSize.set(2048L);
        p4StartRequestCapture.set(null);
        p4GetCalls.set(0);
        sqsSendCalls.set(0);

        customerToken = authService.register(new RegisterRequest("Cust User", "cust.p4@test.com", "Password123!")).token();
        customer = userRepository.findByEmail("cust.p4@test.com").orElseThrow();

        authService.register(new RegisterRequest("Admin User", "admin.p4@test.com", "Password123!"));
        User admin = userRepository.findByEmail("admin.p4@test.com").orElseThrow();
        admin.setRole(User.Role.ADMIN);
        userRepository.save(admin);
        adminToken = jwtService.generateToken(admin);
    }

    @Test
    void fullS3EventToAsyncTextractNotificationAndPaginatedCompletion() throws Exception {
        Document doc = documentRepository.save(Document.builder()
                .documentId("DOC_P4_FLOW_1")
                .user(customer)
                .fileName("invoice sample.pdf")
                .fileType("application/pdf")
                .fileSize(2048L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_FLOW_1/invoice sample.pdf")
                .status(Document.Status.PENDING)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        String s3EventJson = """
                {
                  "Records": [
                    {
                      "eventSource": "aws:s3",
                      "eventName": "ObjectCreated:Put",
                      "s3": {
                        "bucket": { "name": "test-bucket" },
                        "object": { "key": "documents/DOC_P4_FLOW_1/invoice+sample.pdf", "size": 2048 }
                      }
                    }
                  ]
                }
                """;

        worker.onSqsMessage(s3EventJson);

        Document afterStart = documentRepository.findByDocumentId("DOC_P4_FLOW_1").orElseThrow();
        assertEquals(Document.Status.PROCESSING, afterStart.getStatus());
        assertEquals("textract-async-job-401", afterStart.getTextractJobId());
        assertEquals(1, afterStart.getProcessingAttempts());

        StartDocumentTextDetectionRequest startReq = p4StartRequestCapture.get();
        assertNotNull(startReq);
        assertNotNull(startReq.notificationChannel());
        assertEquals("arn:aws:sns:us-east-1:111122223333:docflow-textract-test",
                startReq.notificationChannel().snsTopicArn());
        assertEquals("arn:aws:iam::111122223333:role/DocFlowTextractNotifyRole",
                startReq.notificationChannel().roleArn());

        sqsSendCalls.set(0);
        mockMvc.perform(post("/api/v1/documents/" + doc.getDocumentId() + "/confirm-upload")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk());
        assertEquals(0, sqsSendCalls.get(), "confirm-upload while PROCESSING must not enqueue duplicate SQS event");

        worker.onSqsMessage(s3EventJson);
        assertEquals(1, documentRepository.findByDocumentId("DOC_P4_FLOW_1").orElseThrow().getProcessingAttempts());

        String innerTextractJson = """
                {"JobId":"textract-async-job-401","Status":"SUCCEEDED","API":"StartDocumentTextDetection"}
                """;
        String snsEnvelope = """
                {"Type":"Notification","Message":%s}
                """.formatted(new ObjectMapper().writeValueAsString(innerTextractJson));

        resultHandler.handleTextractCompletion(snsEnvelope);

        assertEquals(2, p4GetCalls.get());

        Document completed = documentRepository.findByDocumentId("DOC_P4_FLOW_1").orElseThrow();
        assertEquals(Document.Status.COMPLETED, completed.getStatus());
        assertEquals(DocumentType.INVOICE, completed.getDetectedDocumentType());

        DocumentResult result = documentResultRepository.findByDocumentId(completed.getId()).orElseThrow();
        assertTrue(result.getExtractedText().contains("Invoice Number: INV-P4-778"));
        assertTrue(result.getExtractedText().contains("Grand Total: $118.00"));

        resultHandler.handleTextractCompletion(snsEnvelope);
        assertEquals(2, p4GetCalls.get());

        String lateFailure = """
                {"JobId":"textract-async-job-401","Status":"FAILED"}
                """;
        resultHandler.handleTextractCompletion(lateFailure);
        assertEquals(Document.Status.COMPLETED,
                documentRepository.findByDocumentId("DOC_P4_FLOW_1").orElseThrow().getStatus());
    }

    @Test
    void rejectsSpoofedSignatureWrongBucketAndUnknownJobIdSafely() {
        long rejectedBefore = metricsService.snapshot().getOrDefault("uploadEventsRejected", 0L);

        String wrongBucketEvent = """
                {"Records":[{"eventSource":"aws:s3","eventName":"ObjectCreated:Put","s3":{"bucket":{"name":"attacker-bucket"},"object":{"key":"documents/X/doc.pdf","size":100}}}]}
                """;
        worker.onSqsMessage(wrongBucketEvent);
        assertTrue(metricsService.snapshot().get("uploadEventsRejected") > rejectedBefore);

        resultHandler.handleTextractCompletion("{\"JobId\":\"unknown-job-999\",\"Status\":\"SUCCEEDED\"}");

        documentRepository.save(Document.builder()
                .documentId("DOC_P4_SPOOF")
                .user(customer)
                .fileName("fake.pdf")
                .fileType("application/pdf")
                .fileSize(512L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_SPOOF/fake.pdf")
                .status(Document.Status.PENDING)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        p4PrefixBytes.set("NOT A REAL PDF FILE".getBytes(StandardCharsets.UTF_8));
        String spoofS3Event = """
                {"Records":[{"eventSource":"aws:s3","eventName":"ObjectCreated:Put","s3":{"bucket":{"name":"test-bucket"},"object":{"key":"documents/DOC_P4_SPOOF/fake.pdf","size":512}}}]}
                """;

        assertDoesNotThrow(() -> worker.onSqsMessage(spoofS3Event));

        Document afterSpoof = documentRepository.findByDocumentId("DOC_P4_SPOOF").orElseThrow();
        assertEquals(Document.Status.FAILED, afterSpoof.getStatus());
        assertNull(afterSpoof.getNextRetryAt());
        assertTrue(afterSpoof.getErrorMessage().contains("signature"));
    }

    @Test
    void textractFailedNotificationMarksFailedAndSchedulesRetry() {
        documentRepository.save(Document.builder()
                .documentId("DOC_P4_TEX_FAIL")
                .user(customer)
                .fileName("broken.pdf")
                .fileType("application/pdf")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_TEX_FAIL/broken.pdf")
                .status(Document.Status.PROCESSING)
                .textractJobId("job-fail-123")
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        resultHandler.handleTextractCompletion("{\"JobId\":\"job-fail-123\",\"Status\":\"FAILED\"}");

        Document failed = documentRepository.findByDocumentId("DOC_P4_TEX_FAIL").orElseThrow();
        assertEquals(Document.Status.FAILED, failed.getStatus());
        assertNotNull(failed.getNextRetryAt());
        assertTrue(failed.getErrorMessage().contains("job-fail-123"));
    }

    @Test
    void productionConfigValidatorFailsFastWhenProdEnvIsIncomplete() {
        ProductionConfigValidator validator = new ProductionConfigValidator();
        ReflectionTestUtils.setField(validator, "awsRegion", "us-east-1");
        ReflectionTestUtils.setField(validator, "s3Bucket", "prod-bucket");
        ReflectionTestUtils.setField(validator, "uploadQueueUrl", "");
        ReflectionTestUtils.setField(validator, "uploadDlqUrl", "");
        ReflectionTestUtils.setField(validator, "completionQueueUrl", "");
        ReflectionTestUtils.setField(validator, "completionDlqUrl", "");
        ReflectionTestUtils.setField(validator, "snsTopicArn", "");
        ReflectionTestUtils.setField(validator, "textractRoleArn", "");
        ReflectionTestUtils.setField(validator, "jwtSecret", "mySecretKeyForSigningTokens");

        IllegalStateException ex = assertThrows(IllegalStateException.class, validator::validateProductionConfiguration);
        assertTrue(ex.getMessage().contains("AWS_SQS_UPLOAD_QUEUE_URL"));
        assertTrue(ex.getMessage().contains("JWT_SECRET"));

        ReflectionTestUtils.setField(validator, "uploadQueueUrl", "https://sqs.us-east-1.amazonaws.com/1/u");
        ReflectionTestUtils.setField(validator, "uploadDlqUrl", "https://sqs.us-east-1.amazonaws.com/1/udlq");
        ReflectionTestUtils.setField(validator, "completionQueueUrl", "https://sqs.us-east-1.amazonaws.com/1/c");
        ReflectionTestUtils.setField(validator, "completionDlqUrl", "https://sqs.us-east-1.amazonaws.com/1/cdlq");
        ReflectionTestUtils.setField(validator, "snsTopicArn", "arn:aws:sns:us-east-1:1:topic");
        ReflectionTestUtils.setField(validator, "textractRoleArn", "arn:aws:iam::1:role/textract");
        ReflectionTestUtils.setField(validator, "jwtSecret", "StrongProdSecretKeyWithMoreThanSixtyFourCharactersForHS256SecurityValidation");

        assertDoesNotThrow(validator::validateProductionConfiguration);
    }

    @Test
    void adminMonitoringEndpointEnforcesRbacAndReturnsMetrics() throws Exception {
        mockMvc.perform(get("/api/v1/admin/monitoring")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/monitoring")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.uploadEventsReceived").exists())
                .andExpect(jsonPath("$.dlqCount").exists());
    }
}
