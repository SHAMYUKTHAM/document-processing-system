package com.documentprocessor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Optional read-only smoke test for real AWS environments.
 * Disabled by default; only executes when RUN_LIVE_AWS_TESTS=true is explicitly set.
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_AWS_TESTS", matches = "true")
class OptionalLiveAwsIntegrationTest {

    @Test
    void verifiesConfiguredBucketHeadAccessReadOnly() {
        String bucket = System.getenv("AWS_S3_BUCKET");
        String region = System.getenv().getOrDefault("AWS_REGION", "us-east-1");
        assertNotNull(bucket, "AWS_S3_BUCKET must be configured when RUN_LIVE_AWS_TESTS=true");

        try (S3Client s3 = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build()) {
            assertDoesNotThrow(() -> s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build()));
        }
    }
}
