package com.documentprocessor.config;

import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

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

    @Bean
    public SqsTemplate sqsTemplate(SqsAsyncClient sqsAsyncClient) {
        return SqsTemplate.builder()
                .sqsAsyncClient(sqsAsyncClient)
                .build();
    }

    @Bean
    public Executor sqsTaskExecutor() {
        return Executors.newFixedThreadPool(5);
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
}
