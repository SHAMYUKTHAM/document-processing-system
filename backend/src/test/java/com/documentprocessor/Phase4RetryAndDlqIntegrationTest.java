package com.documentprocessor;

import com.documentprocessor.dto.RegisterRequest;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.User;
import com.documentprocessor.exception.TransientProcessingException;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.repository.UserRepository;
import com.documentprocessor.service.AuthService;
import com.documentprocessor.service.S3Service;
import com.documentprocessor.service.TextractService;
import com.documentprocessor.worker.DeadLetterQueueWorker;
import com.documentprocessor.worker.DocumentProcessingWorker;
import com.documentprocessor.worker.DocumentRetryScheduler;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextRequest;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextResponse;

import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "app.aws.s3.strict-validation=true",
        "app.aws.sqs.processing-queue-url=https://sqs.us-east-1.amazonaws.com/1/upload-test",
        "app.aws.sqs.listener.enabled=true",
        "spring.cloud.aws.sqs.enabled=false"
})
@ActiveProfiles("test")
class Phase4RetryAndDlqIntegrationTest {

    @TestConfiguration
    static class RetryStubConfig {

        @Bean("throwTransientTextract")
        AtomicBoolean throwTransientTextract() {
            return new AtomicBoolean(false);
        }

        @Bean
        @Primary
        SqsTemplate retryStubSqsTemplate() {
            SqsAsyncClient fakeSqs = (SqsAsyncClient) Proxy.newProxyInstance(
                    SqsAsyncClient.class.getClassLoader(),
                    new Class<?>[]{SqsAsyncClient.class},
                    (proxy, method, args) -> {
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        if ("equals".equals(method.getName())) return proxy == (args != null && args.length > 0 ? args[0] : null);
                        if ("toString".equals(method.getName())) return "StubRetrySqsAsyncClient";
                        if ("getQueueUrl".equals(method.getName())) {
                            return CompletableFuture.completedFuture(
                                    GetQueueUrlResponse.builder().queueUrl("https://sqs.us-east-1.amazonaws.com/1/upload-test").build());
                        }
                        if ("sendMessage".equals(method.getName())) {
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
        S3Service retryStubS3Service(S3Client s3Client, S3Presigner s3Presigner) {
            byte[] pngHeader = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
            return new S3Service(s3Client, s3Presigner, "test-bucket") {
                @Override
                public HeadObjectResponse getObjectMetadata(String key) {
                    return HeadObjectResponse.builder()
                            .contentLength(1024L)
                            .contentType("image/png")
                            .build();
                }

                @Override
                public byte[] readObjectPrefix(String key, int maxBytes) {
                    return pngHeader;
                }

                @Override
                public byte[] getObjectBytes(String key) {
                    return pngHeader;
                }
            };
        }

        @Bean
        @Primary
        TextractClient retryStubTextractClient(@Qualifier("throwTransientTextract") AtomicBoolean throwTransient) {
            return (TextractClient) Proxy.newProxyInstance(
                    TextractClient.class.getClassLoader(),
                    new Class<?>[]{TextractClient.class},
                    (proxy, method, args) -> {
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        if ("equals".equals(method.getName())) return proxy == (args != null && args.length > 0 ? args[0] : null);
                        if ("toString".equals(method.getName())) return "StubRetryTextractClient";
                        if ("detectDocumentText".equals(method.getName()) && args != null && args.length > 0 && args[0] instanceof DetectDocumentTextRequest) {
                            if (throwTransient.get()) {
                                throw SdkClientException.create("Simulated Textract network timeout");
                            }
                            return DetectDocumentTextResponse.builder().blocks(List.of()).build();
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
        TextractService retryRealTextractService(TextractClient textractClient) {
            return new TextractService(textractClient, "us-east-1");
        }
    }

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentResultRepository documentResultRepository;

    @Autowired
    private DocumentProcessingWorker worker;

    @Autowired
    private DeadLetterQueueWorker dlqWorker;

    @Autowired
    private DocumentRetryScheduler retryScheduler;

    @Autowired
    @Qualifier("throwTransientTextract")
    private AtomicBoolean throwTransientTextract;

    private User customer;

    @BeforeEach
    void setUp() {
        documentResultRepository.deleteAll();
        documentRepository.deleteAll();
        userRepository.deleteAll();
        throwTransientTextract.set(false);
        authService.register(new RegisterRequest("Retry User", "retry.p4@test.com", "Password123!"));
        customer = userRepository.findByEmail("retry.p4@test.com").orElseThrow();
    }

    @Test
    void transientAwsFailureSchedulesExponentialRetryAndRethrowsForSqs() {
        throwTransientTextract.set(true);

        documentRepository.save(Document.builder()
                .documentId("DOC_P4_TRANS_1")
                .user(customer)
                .fileName("scan.png")
                .fileType("image/png")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_TRANS_1/scan.png")
                .status(Document.Status.PENDING)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        String s3Event = """
                {"Records":[{"eventSource":"aws:s3","eventName":"ObjectCreated:Put","s3":{"bucket":{"name":"test-bucket"},"object":{"key":"documents/DOC_P4_TRANS_1/scan.png","size":1024}}}]}
                """;

        assertThrows(TransientProcessingException.class, () -> worker.onSqsMessage(s3Event));

        Document failed = documentRepository.findByDocumentId("DOC_P4_TRANS_1").orElseThrow();
        assertEquals(Document.Status.FAILED, failed.getStatus());
        assertEquals(1, failed.getProcessingAttempts());
        assertNotNull(failed.getLastProcessingAttemptAt());
        assertNotNull(failed.getNextRetryAt());
    }

    @Test
    void scheduledRetryClaimsEligibleFailedDocsAtomicallyWithoutDoubleScheduling() throws Exception {
        documentRepository.save(Document.builder()
                .documentId("DOC_P4_DUE_RETRY")
                .user(customer)
                .fileName("due.png")
                .fileType("image/png")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_DUE_RETRY/due.png")
                .status(Document.Status.FAILED)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now().minusSeconds(10))
                .dlqMoved(false)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentRepository.save(Document.builder()
                .documentId("DOC_P4_FUTURE_RETRY")
                .user(customer)
                .fileName("future.png")
                .fileType("image/png")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_FUTURE_RETRY/future.png")
                .status(Document.Status.FAILED)
                .retryCount(1)
                .nextRetryAt(LocalDateTime.now().plusMinutes(5))
                .dlqMoved(false)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentRepository.save(Document.builder()
                .documentId("DOC_P4_DLQ_EXCLUDED")
                .user(customer)
                .fileName("dlq.png")
                .fileType("image/png")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_DLQ_EXCLUDED/dlq.png")
                .status(Document.Status.FAILED)
                .retryCount(1)
                .nextRetryAt(LocalDateTime.now().minusSeconds(10))
                .dlqMoved(true)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        Callable<Integer> runRetry = () -> {
            assertTrue(gate.await(5, TimeUnit.SECONDS));
            return retryScheduler.retryEligibleFailedDocuments();
        };

        Future<Integer> f1 = pool.submit(runRetry);
        Future<Integer> f2 = pool.submit(runRetry);
        gate.countDown();

        int totalClaimed = f1.get(10, TimeUnit.SECONDS) + f2.get(10, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertEquals(1, totalClaimed);

        Document dueAfter = documentRepository.findByDocumentId("DOC_P4_DUE_RETRY").orElseThrow();
        assertEquals(Document.Status.PENDING, dueAfter.getStatus());
        assertEquals(1, dueAfter.getRetryCount());
        assertNull(dueAfter.getNextRetryAt());

        assertEquals(Document.Status.FAILED,
                documentRepository.findByDocumentId("DOC_P4_FUTURE_RETRY").orElseThrow().getStatus());
        assertEquals(Document.Status.FAILED,
                documentRepository.findByDocumentId("DOC_P4_DLQ_EXCLUDED").orElseThrow().getStatus());
    }

    @Test
    void dlqWorkersMarkUploadAndCompletionFailuresWithoutOverwritingCompleted() {
        documentRepository.save(Document.builder()
                .documentId("DOC_P4_UPLOAD_DLQ")
                .user(customer)
                .fileName("u.pdf")
                .fileType("application/pdf")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_UPLOAD_DLQ/u.pdf")
                .status(Document.Status.FAILED)
                .dlqMoved(false)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentRepository.save(Document.builder()
                .documentId("DOC_P4_COMP_DLQ")
                .user(customer)
                .fileName("c.pdf")
                .fileType("application/pdf")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_COMP_DLQ/c.pdf")
                .status(Document.Status.PROCESSING)
                .textractJobId("job-dlq-777")
                .dlqMoved(false)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        documentRepository.save(Document.builder()
                .documentId("DOC_P4_ALREADY_DONE")
                .user(customer)
                .fileName("done.pdf")
                .fileType("application/pdf")
                .fileSize(1024L)
                .s3Bucket("test-bucket")
                .s3Key("documents/DOC_P4_ALREADY_DONE/done.pdf")
                .status(Document.Status.COMPLETED)
                .dlqMoved(false)
                .requestedDocumentType(DocumentType.AUTO)
                .uploadedAt(LocalDateTime.now())
                .build());

        dlqWorker.handleUploadDlqMessage("""
                {"documentId":"DOC_P4_UPLOAD_DLQ","bucketName":"test-bucket","s3Key":"documents/DOC_P4_UPLOAD_DLQ/u.pdf","fileType":"application/pdf"}
                """);
        dlqWorker.handleCompletionDlqMessage("{\"JobId\":\"job-dlq-777\",\"Status\":\"SUCCEEDED\"}");
        dlqWorker.handleUploadDlqMessage("""
                {"documentId":"DOC_P4_ALREADY_DONE","bucketName":"test-bucket","s3Key":"documents/DOC_P4_ALREADY_DONE/done.pdf","fileType":"application/pdf"}
                """);

        Document uDlq = documentRepository.findByDocumentId("DOC_P4_UPLOAD_DLQ").orElseThrow();
        assertTrue(uDlq.isDlqMoved());
        assertEquals(Document.Status.FAILED, uDlq.getStatus());

        Document cDlq = documentRepository.findByDocumentId("DOC_P4_COMP_DLQ").orElseThrow();
        assertTrue(cDlq.isDlqMoved());
        assertEquals(Document.Status.FAILED, cDlq.getStatus());

        Document done = documentRepository.findByDocumentId("DOC_P4_ALREADY_DONE").orElseThrow();
        assertEquals(Document.Status.COMPLETED, done.getStatus());
        assertFalse(done.isDlqMoved());
    }
}
