package com.documentprocessor.service.extraction;

import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Coordinates document-type-specific structured extraction using registered DocumentExtractor strategies.
 * Never alters OCR output and safely handles unsupported/OTHER types or extractor failures.
 */
@Service
public class StructuredExtractionService {

    private static final Logger logger = LoggerFactory.getLogger(StructuredExtractionService.class);

    private final Map<DocumentType, DocumentExtractor> extractorsByType;
    private final ObjectMapper objectMapper;

    public StructuredExtractionService(List<DocumentExtractor> extractors, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        Map<DocumentType, DocumentExtractor> registry = new EnumMap<>(DocumentType.class);
        if (extractors != null) {
            for (DocumentExtractor extractor : extractors) {
                registry.put(extractor.supportedType(), extractor);
            }
        }
        this.extractorsByType = Map.copyOf(registry);
    }

    public static StructuredExtractionService createDefault(ObjectMapper objectMapper) {
        ExtractionValidationService validator = new ExtractionValidationService(objectMapper);
        return new StructuredExtractionService(
                List.of(
                        new InvoiceExtractor(validator),
                        new ResumeExtractor(validator),
                        new MarksheetExtractor(validator)
                ),
                objectMapper
        );
    }

    public ExtractionResult extract(DocumentType detectedDocumentType, String ocrText) {
        DocumentType effectiveType = detectedDocumentType != null ? detectedDocumentType : DocumentType.OTHER;
        DocumentExtractor extractor = extractorsByType.get(effectiveType);

        if (extractor == null) {
            return new ExtractionResult(
                    "1.0",
                    effectiveType,
                    ExtractionStatus.NEEDS_REVIEW,
                    Map.of(),
                    List.of(),
                    List.of(),
                    List.of("No structured schema applied for document type: " + effectiveType),
                    true
            );
        }

        try {
            return extractor.extract(ocrText);
        } catch (Exception e) {
            logger.error("Structured extraction failed for type {}", effectiveType, e);
            return new ExtractionResult(
                    "1.0",
                    effectiveType,
                    ExtractionStatus.FAILED,
                    Map.of(),
                    List.of(),
                    List.of(),
                    List.of("Structured extraction failed: " + e.getMessage()),
                    true
            );
        }
    }

    public String serializeResult(ExtractionResult result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            logger.error("Failed to serialize ExtractionResult to JSON", e);
            return "{}";
        }
    }
}
