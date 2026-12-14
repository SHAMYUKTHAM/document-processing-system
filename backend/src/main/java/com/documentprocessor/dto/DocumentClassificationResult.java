package com.documentprocessor.dto;

import com.documentprocessor.entity.DocumentType;

import java.util.List;

/**
 * Output of content-based document classification.
 * Confidence values are normalized strictly in the [0.0, 1.0] decimal range.
 */
public record DocumentClassificationResult(
        DocumentType detectedDocumentType,
        double classificationConfidence,
        List<String> matchedIndicators,
        String classificationReason,
        boolean requiresManualReview
) {
    public DocumentClassificationResult {
        matchedIndicators = matchedIndicators != null ? List.copyOf(matchedIndicators) : List.of();
        classificationConfidence = Math.max(0.0, Math.min(1.0, classificationConfidence));
    }
}
