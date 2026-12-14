package com.documentprocessor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DocumentProcessingApplication {

    public static void main(String[] args) {
        SpringApplication.run(DocumentProcessingApplication.class, args);
    }
}