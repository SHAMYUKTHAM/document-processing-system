package com.documentprocessor.dto;

import java.time.LocalDateTime;

public record DocumentResultResponse(
        Long id,
        String documentId,
        String extractedText,
        String extractionMetadata,
        LocalDateTime createdAt
) {}