package com.documentprocessor.config;

import io.awspring.cloud.sqs.config.SqsMessageListenerContainerFactory;
import io.awspring.cloud.sqs.listener.acknowledgement.handler.AcknowledgementMode;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

@Configuration
public class SqsConfig {

    @Value("${app.aws.sqs.processing-queue-url:}")
    private String processingQueueUrl;

    @Value("${app.aws.sqs.completion-queue-url:}")
    private String completionQueueUrl;

    @Value("${app.aws.sqs.dlq-url:}")
    private String dlqUrl;

    @Value("${app.aws.sqs.completion-dlq-url:}")
    private String completionDlqUrl;

    @Value("${app.aws.sqs.wait-time-seconds:20}")
    private int waitTimeSeconds;

    @Value("${app.aws.sqs.visibility-timeout-seconds:60}")
    private int visibilityTimeoutSeconds;

    @Value("${app.aws.sqs.max-messages-per-poll:5}")
    private int maxMessagesPerPoll;

    @Value("${app.aws.sqs.max-concurrent-messages:5}")
    private int maxConcurrentMessages;

    @Bean
    public SqsTemplate sqsTemplate(SqsAsyncClient sqsAsyncClient) {
        return SqsTemplate.builder()
                .sqsAsyncClient(sqsAsyncClient)
                .build();
    }

    @Bean
    public SqsMessageListenerContainerFactory<Object> defaultSqsListenerContainerFactory(
            SqsAsyncClient sqsAsyncClient) {
        return SqsMessageListenerContainerFactory.builder()
                .configure(options -> options
                        .pollTimeout(Duration.ofSeconds(Math.max(1, waitTimeSeconds)))
                        .messageVisibility(Duration.ofSeconds(Math.max(10, visibilityTimeoutSeconds)))
                        .maxMessagesPerPoll(Math.max(1, Math.min(10, maxMessagesPerPoll)))
                        .maxConcurrentMessages(Math.max(1, maxConcurrentMessages))
                        .acknowledgementMode(AcknowledgementMode.ON_SUCCESS))
                .sqsAsyncClient(sqsAsyncClient)
                .build();
    }

    @Bean
    public Executor sqsTaskExecutor() {
        return Executors.newFixedThreadPool(Math.max(2, maxConcurrentMessages));
    }

    @Bean
    public String processingQueueUrl() {
        return processingQueueUrl;
    }

    @Bean
    public String completionQueueUrl() {
        return completionQueueUrl;
    }

    @Bean
    public String dlqUrl() {
        return dlqUrl;
    }

    @Bean
    public String completionDlqUrl() {
        return completionDlqUrl;
    }
}
