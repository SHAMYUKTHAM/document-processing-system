package com.documentprocessor.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.util.ArrayList;
import java.util.List;

/**
 * Fails fast on startup in production if required AWS or JWT configuration is missing or placeholder.
 */
@Configuration
@Profile("prod")
public class ProductionConfigValidator {

    @Value("${app.aws.region:}")
    private String awsRegion;

    @Value("${app.aws.s3.bucket:}")
    private String s3Bucket;

    @Value("${app.aws.sqs.processing-queue-url:}")
    private String uploadQueueUrl;

    @Value("${app.aws.sqs.dlq-url:}")
    private String uploadDlqUrl;

    @Value("${app.aws.sqs.completion-queue-url:}")
    private String completionQueueUrl;

    @Value("${app.aws.sqs.completion-dlq-url:}")
    private String completionDlqUrl;

    @Value("${app.aws.sns.textract-topic-arn:}")
    private String snsTopicArn;

    @Value("${app.aws.textract.notification-role-arn:}")
    private String textractRoleArn;

    @Value("${app.jwt.secret:}")
    private String jwtSecret;

    @PostConstruct
    public void validateProductionConfiguration() {
        List<String> missing = new ArrayList<>();
        checkRequired("AWS_REGION", awsRegion, missing);
        checkRequired("AWS_S3_BUCKET", s3Bucket, missing);
        checkRequired("AWS_SQS_UPLOAD_QUEUE_URL", uploadQueueUrl, missing);
        checkRequired("AWS_SQS_UPLOAD_DLQ_URL", uploadDlqUrl, missing);
        checkRequired("AWS_SQS_TEXTRACT_COMPLETION_QUEUE_URL", completionQueueUrl, missing);
        checkRequired("AWS_SQS_TEXTRACT_COMPLETION_DLQ_URL", completionDlqUrl, missing);
        checkRequired("AWS_SNS_TEXTRACT_TOPIC_ARN", snsTopicArn, missing);
        checkRequired("AWS_TEXTRACT_NOTIFICATION_ROLE_ARN", textractRoleArn, missing);

        if (jwtSecret == null || jwtSecret.isBlank()
                || jwtSecret.contains("mySecretKeyForSigningTokens")
                || jwtSecret.contains("DevelopmentModeOnly")) {
            missing.add("JWT_SECRET (must not use default placeholder)");
        }

        if (!missing.isEmpty()) {
            throw new IllegalStateException(
                    "Missing or invalid required production configuration: " + String.join(", ", missing));
        }
    }

    private void checkRequired(String name, String value, List<String> missing) {
        if (value == null || value.isBlank() || value.contains("123456789012")) {
            missing.add(name);
        }
    }
}
