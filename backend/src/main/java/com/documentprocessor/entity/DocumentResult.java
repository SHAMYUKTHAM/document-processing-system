package com.documentprocessor.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "document_results", indexes = {
        @Index(name = "idx_document_results_document_id", columnList = "document_id"),
        @Index(name = "idx_document_results_created_at", columnList = "created_at DESC")
})
public class DocumentResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false, unique = true)
    private Document document;

    @Column(name = "extracted_text", columnDefinition = "TEXT", nullable = false)
    private String extractedText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "extraction_metadata", columnDefinition = "jsonb")
    private String extractionMetadata;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public DocumentResult() {
    }

    public DocumentResult(Long id, Document document, String extractedText, String extractionMetadata, LocalDateTime createdAt) {
        this.id = id;
        this.document = document;
        this.extractedText = extractedText;
        this.extractionMetadata = extractionMetadata;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Document getDocument() { return document; }
    public void setDocument(Document document) { this.document = document; }

    public String getExtractedText() { return extractedText; }
    public void setExtractedText(String extractedText) { this.extractedText = extractedText; }

    public String getExtractionMetadata() { return extractionMetadata; }
    public void setExtractionMetadata(String extractionMetadata) { this.extractionMetadata = extractionMetadata; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long id;
        private Document document;
        private String extractedText;
        private String extractionMetadata;
        private LocalDateTime createdAt;

        public Builder id(Long id) { this.id = id; return this; }
        public Builder document(Document document) { this.document = document; return this; }
        public Builder extractedText(String extractedText) { this.extractedText = extractedText; return this; }
        public Builder extractionMetadata(String extractionMetadata) { this.extractionMetadata = extractionMetadata; return this; }
        public Builder createdAt(LocalDateTime createdAt) { this.createdAt = createdAt; return this; }

        public DocumentResult build() {
            DocumentResult result = new DocumentResult();
            result.id = this.id;
            result.document = this.document;
            result.extractedText = this.extractedText;
            result.extractionMetadata = this.extractionMetadata != null ? this.extractionMetadata : "{}";
            result.createdAt = this.createdAt;
            return result;
        }
    }
}
