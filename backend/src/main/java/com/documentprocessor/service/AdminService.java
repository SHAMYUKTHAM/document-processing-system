package com.documentprocessor.service;

import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.entity.Document;
import com.documentprocessor.repository.DocumentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {

    private final DocumentRepository documentRepository;

    public AdminService(DocumentRepository documentRepository) {
        this.documentRepository = documentRepository;
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getAllDocuments(int page, int size,
                                                   Document.Status status,
                                                   String fileType) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Document> documents;

        if (status != null && fileType != null) {
            documents = documentRepository.findAll(pageable);
        } else if (status != null) {
            documents = documentRepository.findByStatus(status, pageable);
        } else {
            documents = documentRepository.findAll(pageable);
        }

        return documents.map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getFailedDocuments(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Document> documents = documentRepository.findByStatus(Document.Status.FAILED, pageable);
        return documents.map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public DocumentResponse getDocumentById(Long documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));
        return mapToResponse(document);
    }

    @Transactional
    public void retryDocument(Long documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (document.getStatus() != Document.Status.FAILED) {
            throw new RuntimeException("Only failed documents can be retried");
        }

        // Reset for retry
        document.setStatus(Document.Status.PENDING);
        document.setErrorMessage(null);
        document.setTextractJobId(null);
        document.setRetryCount(document.getRetryCount() + 1);
        documentRepository.save(document);

        // Note: Actual retry would need to enqueue a new SQS message
        // This would require access to SQS service or additional message sending infrastructure
    }

    @Transactional(readOnly = true)
    public DashboardStats getDashboardStats() {
        long totalDocuments = documentRepository.count();
        long pendingDocuments = documentRepository.countByStatus(Document.Status.PENDING);
        long processingDocuments = documentRepository.countByStatus(Document.Status.PROCESSING);
        long completedDocuments = documentRepository.countByStatus(Document.Status.COMPLETED);
        long failedDocuments = documentRepository.countByStatus(Document.Status.FAILED);

        return new DashboardStats(
                totalDocuments,
                pendingDocuments,
                processingDocuments,
                completedDocuments,
                failedDocuments
        );
    }

    private DocumentResponse mapToResponse(Document document) {
        if (document == null) {
            return null;
        }
        DocumentResponse response = new DocumentResponse(
                document.getId(),
                document.getDocumentId(),
                document.getFileName(),
                document.getFileType(),
                document.getFileSize(),
                document.getS3Bucket(),
                document.getS3Key(),
                document.getStatus(),
                document.getErrorMessage(),
                document.getRetryCount(),
                document.getTextractJobId(),
                document.getUploadedAt(),
                document.getProcessedAt(),
                document.getCreatedAt(),
                document.getUpdatedAt()
        );

        return response;
    }

    public record DashboardStats(
            long totalDocuments,
            long pendingDocuments,
            long processingDocuments,
            long completedDocuments,
            long failedDocuments
    ) {}
}