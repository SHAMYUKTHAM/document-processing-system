package com.documentprocessor.dto;

import com.documentprocessor.entity.Document.Status;
import java.time.LocalDateTime;

public record DocumentResponse(
        Long id,
        String documentId,
        String fileName,
        String fileType,
        Long fileSize,
        String s3Bucket,
        String s3Key,
        Status status,
        String errorMessage,
        Integer retryCount,
        String textractJobId,
        LocalDateTime uploadedAt,
        LocalDateTime processedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}