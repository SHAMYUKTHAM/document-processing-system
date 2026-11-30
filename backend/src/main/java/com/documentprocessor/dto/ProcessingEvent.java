package com.documentprocessor.dto;

public record ProcessingEvent(
        String documentId,
        String bucketName,
        String s3Key,
        String fileType
) {}