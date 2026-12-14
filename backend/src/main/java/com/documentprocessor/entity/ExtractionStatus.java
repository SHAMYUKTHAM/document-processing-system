package com.documentprocessor.entity;

/**
 * Quality status of structured extraction, kept distinct from overall document OCR processing Status.
 */
public enum ExtractionStatus {
    COMPLETED,
    PARTIAL,
    NEEDS_REVIEW,
    FAILED
}
