package com.documentprocessor.dto;

import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record DocumentResultResponse(
        Long id,
        String documentId,
        String extractedText,
        String extractionMetadata,
        LocalDateTime createdAt,
        DocumentType documentType,
        String schemaVersion,
        DocumentType requestedDocumentType,
        DocumentType detectedDocumentType,
        Double classificationConfidence,
        boolean requiresManualReview,
        String classificationReason,
        ExtractionStatus extractionStatus,
        Map<String, Object> extractedData,
        List<String> missingFields,
        List<String> validationWarnings
) {}
