package com.documentprocessor.dto.extraction;

import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;

import java.util.List;
import java.util.Map;

/**
 * Versioned container for structured extraction output stored in document_results.extraction_metadata.
 */
public record ExtractionResult(
        String schemaVersion,
        DocumentType documentType,
        ExtractionStatus extractionStatus,
        Map<String, Object> extractedData,
        List<String> extractedFields,
        List<String> missingFields,
        List<String> validationWarnings,
        boolean requiresManualReview
) {
    public ExtractionResult {
        schemaVersion = (schemaVersion == null || schemaVersion.isBlank()) ? "1.0" : schemaVersion;
        documentType = documentType != null ? documentType : DocumentType.OTHER;
        extractionStatus = extractionStatus != null ? extractionStatus : ExtractionStatus.PARTIAL;
        extractedData = extractedData != null ? extractedData : Map.of();
        extractedFields = extractedFields != null ? List.copyOf(extractedFields) : List.of();
        missingFields = missingFields != null ? List.copyOf(missingFields) : List.of();
        validationWarnings = validationWarnings != null ? List.copyOf(validationWarnings) : List.of();
    }
}
