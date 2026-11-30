package com.documentprocessor.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.cloud.aws.messaging.config.annotation.EnableSqs;
import org.springframework.cloud.aws.messaging.core.QueueTemplate;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import software.amazon.awssdk.services.sqs.SqsClient;

@Configuration
@EnableSqs
public class SqsConfig {

    @Value("${app.aws.sqs.processing-queue-url:}")
    private String processingQueueUrl;

    @Value("${app.aws.sqs.completion-queue-url:}")
    private String completionQueueUrl;

    @Value("${app.aws.sqs.dlq-url:}")
    private String dlqUrl;

    @Bean
    public QueueTemplate queueTemplate(SqsClient sqsClient) {
        QueueTemplate queueTemplate = new QueueTemplate();
        queueTemplate.setSqsClient(sqsClient);
        return queueTemplate;
    }

    @Bean
    public TaskExecutor sqsTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(5);
        executor.setMaxPoolSize(10);
        executor.setQueueCapacity(25);
        executor.setThreadNamePrefix("sqs-processor-");
        executor.initialize();
        return executor;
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