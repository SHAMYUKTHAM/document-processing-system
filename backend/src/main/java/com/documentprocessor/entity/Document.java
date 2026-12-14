package com.documentprocessor.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "documents", indexes = {
        @Index(name = "idx_documents_document_id", columnList = "document_id"),
        @Index(name = "idx_documents_user_id", columnList = "user_id"),
        @Index(name = "idx_documents_status", columnList = "status"),
        @Index(name = "idx_documents_uploaded_at", columnList = "uploaded_at DESC"),
        @Index(name = "idx_documents_file_type", columnList = "file_type"),
        @Index(name = "idx_documents_retry_count", columnList = "retry_count"),
        @Index(name = "idx_documents_textract_job_id", columnList = "textract_job_id"),
        @Index(name = "idx_documents_detected_document_type", columnList = "detected_document_type"),
        @Index(name = "idx_documents_s3_key", columnList = "s3_key"),
        @Index(name = "idx_documents_user_uploaded_at", columnList = "user_id, uploaded_at DESC"),
        @Index(name = "idx_documents_user_status_uploaded_at", columnList = "user_id, status, uploaded_at DESC"),
        @Index(name = "idx_documents_status_uploaded_at", columnList = "status, uploaded_at DESC"),
        @Index(name = "idx_documents_detected_type_uploaded_at", columnList = "detected_document_type, uploaded_at DESC")
})
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "document_id", nullable = false, unique = true)
    private String documentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "file_type", nullable = false)
    private String fileType;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "s3_bucket", nullable = false)
    private String s3Bucket;

    @Column(name = "s3_key", nullable = false)
    private String s3Key;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "retry_count", nullable = false)
    private Integer retryCount = 0;

    @Column(name = "processing_attempts", nullable = false, columnDefinition = "integer default 0")
    private Integer processingAttempts = 0;

    @Column(name = "last_processing_attempt_at")
    private LocalDateTime lastProcessingAttemptAt;

    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;

    @Column(name = "dlq_moved", nullable = false, columnDefinition = "boolean default false")
    private Boolean dlqMoved = false;

    @Column(name = "textract_job_id")
    private String textractJobId;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_document_type", nullable = false, length = 50, columnDefinition = "varchar(50) default 'AUTO'")
    private DocumentType requestedDocumentType = DocumentType.AUTO;

    @Enumerated(EnumType.STRING)
    @Column(name = "detected_document_type", length = 50)
    private DocumentType detectedDocumentType;

    @Column(name = "classification_confidence")
    private Double classificationConfidence;

    @Version
    @Column(name = "version", nullable = false, columnDefinition = "bigint default 0")
    private Long version;

    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Document() {
    }

    public Document(Long id, String documentId, User user, String fileName, String fileType, Long fileSize,
                    String s3Bucket, String s3Key, Status status, String errorMessage, Integer retryCount,
                    String textractJobId, LocalDateTime uploadedAt, LocalDateTime processedAt,
                    LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.documentId = documentId;
        this.user = user;
        this.fileName = fileName;
        this.fileType = fileType;
        this.fileSize = fileSize;
        this.s3Bucket = s3Bucket;
        this.s3Key = s3Key;
        this.status = status;
        this.errorMessage = errorMessage;
        this.retryCount = retryCount != null ? retryCount : 0;
        this.textractJobId = textractJobId;
        this.requestedDocumentType = DocumentType.AUTO;
        this.uploadedAt = uploadedAt;
        this.processedAt = processedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Document(Long id, String documentId, User user, String fileName, String fileType, Long fileSize,
                    String s3Bucket, String s3Key, Status status, String errorMessage, Integer retryCount,
                    String textractJobId, DocumentType requestedDocumentType, DocumentType detectedDocumentType,
                    Double classificationConfidence, LocalDateTime uploadedAt, LocalDateTime processedAt,
                    LocalDateTime createdAt, LocalDateTime updatedAt) {
        this(id, documentId, user, fileName, fileType, fileSize, s3Bucket, s3Key, status, errorMessage, retryCount,
                textractJobId, uploadedAt, processedAt, createdAt, updatedAt);
        this.requestedDocumentType = requestedDocumentType != null ? requestedDocumentType : DocumentType.AUTO;
        this.detectedDocumentType = detectedDocumentType;
        this.classificationConfidence = classificationConfidence;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDocumentId() { return documentId; }
    public void setDocumentId(String documentId) { this.documentId = documentId; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }

    public String getFileType() { return fileType; }
    public void setFileType(String fileType) { this.fileType = fileType; }

    public Long getFileSize() { return fileSize; }
    public void setFileSize(Long fileSize) { this.fileSize = fileSize; }

    public String getS3Bucket() { return s3Bucket; }
    public void setS3Bucket(String s3Bucket) { this.s3Bucket = s3Bucket; }

    public String getS3Key() { return s3Key; }
    public void setS3Key(String s3Key) { this.s3Key = s3Key; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public Integer getRetryCount() { return retryCount; }
    public void setRetryCount(Integer retryCount) { this.retryCount = retryCount; }

    public Integer getProcessingAttempts() { return processingAttempts != null ? processingAttempts : 0; }
    public void setProcessingAttempts(Integer processingAttempts) {
        this.processingAttempts = processingAttempts != null ? processingAttempts : 0;
    }

    public LocalDateTime getLastProcessingAttemptAt() { return lastProcessingAttemptAt; }
    public void setLastProcessingAttemptAt(LocalDateTime lastProcessingAttemptAt) {
        this.lastProcessingAttemptAt = lastProcessingAttemptAt;
    }

    public LocalDateTime getNextRetryAt() { return nextRetryAt; }
    public void setNextRetryAt(LocalDateTime nextRetryAt) { this.nextRetryAt = nextRetryAt; }

    public boolean isDlqMoved() { return Boolean.TRUE.equals(dlqMoved); }
    public void setDlqMoved(Boolean dlqMoved) { this.dlqMoved = Boolean.TRUE.equals(dlqMoved); }

    public String getTextractJobId() { return textractJobId; }
    public void setTextractJobId(String textractJobId) { this.textractJobId = textractJobId; }

    public DocumentType getRequestedDocumentType() {
        return requestedDocumentType != null ? requestedDocumentType : DocumentType.AUTO;
    }
    public void setRequestedDocumentType(DocumentType requestedDocumentType) {
        this.requestedDocumentType = requestedDocumentType != null ? requestedDocumentType : DocumentType.AUTO;
    }

    public DocumentType getDetectedDocumentType() { return detectedDocumentType; }
    public void setDetectedDocumentType(DocumentType detectedDocumentType) { this.detectedDocumentType = detectedDocumentType; }

    public Double getClassificationConfidence() { return classificationConfidence; }
    public void setClassificationConfidence(Double classificationConfidence) { this.classificationConfidence = classificationConfidence; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    @PrePersist
    protected void applyDefaults() {
        if (this.requestedDocumentType == null) {
            this.requestedDocumentType = DocumentType.AUTO;
        }
        if (this.retryCount == null) {
            this.retryCount = 0;
        }
        if (this.processingAttempts == null) {
            this.processingAttempts = 0;
        }
        if (this.dlqMoved == null) {
            this.dlqMoved = false;
        }
    }

    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(LocalDateTime uploadedAt) { this.uploadedAt = uploadedAt; }

    public LocalDateTime getProcessedAt() { return processedAt; }
    public void setProcessedAt(LocalDateTime processedAt) { this.processedAt = processedAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public enum Status {
        PENDING,
        PROCESSING,
        COMPLETED,
        FAILED
    }

    public boolean isProcessingReadyForTextract() {
        return status == Status.PROCESSING && textractJobId != null;
    }

    public static class Builder {
        private Long id;
        private String documentId;
        private User user;
        private String fileName;
        private String fileType;
        private Long fileSize;
        private String s3Bucket;
        private String s3Key;
        private Status status;
        private String errorMessage;
        private Integer retryCount = 0;
        private Integer processingAttempts = 0;
        private LocalDateTime lastProcessingAttemptAt;
        private LocalDateTime nextRetryAt;
        private Boolean dlqMoved = false;
        private String textractJobId;
        private DocumentType requestedDocumentType = DocumentType.AUTO;
        private DocumentType detectedDocumentType;
        private Double classificationConfidence;
        private LocalDateTime uploadedAt;
        private LocalDateTime processedAt;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public Builder id(Long id) { this.id = id; return this; }
        public Builder documentId(String documentId) { this.documentId = documentId; return this; }
        public Builder user(User user) { this.user = user; return this; }
        public Builder fileName(String fileName) { this.fileName = fileName; return this; }
        public Builder fileType(String fileType) { this.fileType = fileType; return this; }
        public Builder fileSize(Long fileSize) { this.fileSize = fileSize; return this; }
        public Builder s3Bucket(String s3Bucket) { this.s3Bucket = s3Bucket; return this; }
        public Builder s3Key(String s3Key) { this.s3Key = s3Key; return this; }
        public Builder status(Status status) { this.status = status; return this; }
        public Builder errorMessage(String errorMessage) { this.errorMessage = errorMessage; return this; }
        public Builder retryCount(Integer retryCount) { this.retryCount = retryCount; return this; }
        public Builder processingAttempts(Integer processingAttempts) {
            this.processingAttempts = processingAttempts != null ? processingAttempts : 0;
            return this;
        }
        public Builder lastProcessingAttemptAt(LocalDateTime lastProcessingAttemptAt) {
            this.lastProcessingAttemptAt = lastProcessingAttemptAt;
            return this;
        }
        public Builder nextRetryAt(LocalDateTime nextRetryAt) { this.nextRetryAt = nextRetryAt; return this; }
        public Builder dlqMoved(Boolean dlqMoved) {
            this.dlqMoved = Boolean.TRUE.equals(dlqMoved);
            return this;
        }
        public Builder textractJobId(String textractJobId) { this.textractJobId = textractJobId; return this; }
        public Builder requestedDocumentType(DocumentType requestedDocumentType) {
            this.requestedDocumentType = requestedDocumentType != null ? requestedDocumentType : DocumentType.AUTO;
            return this;
        }
        public Builder detectedDocumentType(DocumentType detectedDocumentType) {
            this.detectedDocumentType = detectedDocumentType;
            return this;
        }
        public Builder classificationConfidence(Double classificationConfidence) {
            this.classificationConfidence = classificationConfidence;
            return this;
        }
        public Builder uploadedAt(LocalDateTime uploadedAt) { this.uploadedAt = uploadedAt; return this; }
        public Builder processedAt(LocalDateTime processedAt) { this.processedAt = processedAt; return this; }
        public Builder createdAt(LocalDateTime createdAt) { this.createdAt = createdAt; return this; }
        public Builder updatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; return this; }

        public Document build() {
            Document doc = new Document(id, documentId, user, fileName, fileType, fileSize, s3Bucket, s3Key, status,
                    errorMessage, retryCount, textractJobId, requestedDocumentType, detectedDocumentType,
                    classificationConfidence, uploadedAt, processedAt, createdAt, updatedAt);
            doc.setProcessingAttempts(processingAttempts);
            doc.setLastProcessingAttemptAt(lastProcessingAttemptAt);
            doc.setNextRetryAt(nextRetryAt);
            doc.setDlqMoved(dlqMoved);
            return doc;
        }
    }
}
