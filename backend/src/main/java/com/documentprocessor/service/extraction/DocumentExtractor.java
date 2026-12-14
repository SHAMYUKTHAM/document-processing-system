package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.entity.DocumentType;

/**
 * Strategy contract for document-specific structured data extraction.
 */
public interface DocumentExtractor {

    DocumentType supportedType();

    ExtractionResult extract(String ocrText);
}
