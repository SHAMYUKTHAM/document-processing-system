package com.documentprocessor.entity;

/**
 * Supported document categories for classification and structured extraction.
 * {@code AUTO} indicates automatic classification should be applied during processing.
 */
public enum DocumentType {
    AUTO,
    INVOICE,
    RESUME,
    MARKSHEET,
    OTHER
}
