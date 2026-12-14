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

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 50, columnDefinition = "varchar(50) default 'OTHER'")
    private DocumentType documentType = DocumentType.OTHER;

    @Column(name = "schema_version", length = 20, columnDefinition = "varchar(20) default '1.0'")
    private String schemaVersion = "1.0";

    @Enumerated(EnumType.STRING)
    @Column(name = "extraction_status", length = 30)
    private ExtractionStatus extractionStatus;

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
        this.documentType = DocumentType.OTHER;
        this.schemaVersion = "1.0";
        this.createdAt = createdAt;
    }

    public DocumentResult(Long id, Document document, String extractedText, String extractionMetadata,
                          DocumentType documentType, String schemaVersion, LocalDateTime createdAt) {
        this(id, document, extractedText, extractionMetadata, createdAt);
        this.documentType = documentType != null ? documentType : DocumentType.OTHER;
        this.schemaVersion = (schemaVersion != null && !schemaVersion.isBlank()) ? schemaVersion : "1.0";
    }

    public DocumentResult(Long id, Document document, String extractedText, String extractionMetadata,
                          DocumentType documentType, String schemaVersion, ExtractionStatus extractionStatus,
                          LocalDateTime createdAt) {
        this(id, document, extractedText, extractionMetadata, documentType, schemaVersion, createdAt);
        this.extractionStatus = extractionStatus;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Document getDocument() { return document; }
    public void setDocument(Document document) { this.document = document; }

    public String getExtractedText() { return extractedText; }
    public void setExtractedText(String extractedText) { this.extractedText = extractedText; }

    public String getExtractionMetadata() { return extractionMetadata; }
    public void setExtractionMetadata(String extractionMetadata) { this.extractionMetadata = extractionMetadata; }

    public DocumentType getDocumentType() {
        return documentType != null ? documentType : DocumentType.OTHER;
    }
    public void setDocumentType(DocumentType documentType) {
        this.documentType = documentType != null ? documentType : DocumentType.OTHER;
    }

    public String getSchemaVersion() {
        return (schemaVersion != null && !schemaVersion.isBlank()) ? schemaVersion : "1.0";
    }
    public void setSchemaVersion(String schemaVersion) {
        this.schemaVersion = (schemaVersion != null && !schemaVersion.isBlank()) ? schemaVersion : "1.0";
    }

    public ExtractionStatus getExtractionStatus() { return extractionStatus; }
    public void setExtractionStatus(ExtractionStatus extractionStatus) { this.extractionStatus = extractionStatus; }

    @PrePersist
    protected void applyDefaults() {
        if (this.documentType == null) {
            this.documentType = DocumentType.OTHER;
        }
        if (this.schemaVersion == null || this.schemaVersion.isBlank()) {
            this.schemaVersion = "1.0";
        }
        if (this.extractionMetadata == null) {
            this.extractionMetadata = "{}";
        }
    }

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
        private DocumentType documentType = DocumentType.OTHER;
        private String schemaVersion = "1.0";
        private ExtractionStatus extractionStatus;
        private LocalDateTime createdAt;

        public Builder id(Long id) { this.id = id; return this; }
        public Builder document(Document document) { this.document = document; return this; }
        public Builder extractedText(String extractedText) { this.extractedText = extractedText; return this; }
        public Builder extractionMetadata(String extractionMetadata) { this.extractionMetadata = extractionMetadata; return this; }
        public Builder documentType(DocumentType documentType) {
            this.documentType = documentType != null ? documentType : DocumentType.OTHER;
            return this;
        }
        public Builder schemaVersion(String schemaVersion) {
            this.schemaVersion = (schemaVersion != null && !schemaVersion.isBlank()) ? schemaVersion : "1.0";
            return this;
        }
        public Builder extractionStatus(ExtractionStatus extractionStatus) {
            this.extractionStatus = extractionStatus;
            return this;
        }
        public Builder createdAt(LocalDateTime createdAt) { this.createdAt = createdAt; return this; }

        public DocumentResult build() {
            DocumentResult result = new DocumentResult();
            result.id = this.id;
            result.document = this.document;
            result.extractedText = this.extractedText;
            result.extractionMetadata = this.extractionMetadata != null ? this.extractionMetadata : "{}";
            result.documentType = this.documentType != null ? this.documentType : DocumentType.OTHER;
            result.schemaVersion = (this.schemaVersion != null && !this.schemaVersion.isBlank()) ? this.schemaVersion : "1.0";
            result.extractionStatus = this.extractionStatus;
            result.createdAt = this.createdAt;
            return result;
        }
    }
}
