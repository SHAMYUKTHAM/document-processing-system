package com.documentprocessor.service;

import com.documentprocessor.dto.DashboardStats;
import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.UserSummaryResponse;
import com.documentprocessor.entity.Document;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminService {

    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;

    public AdminService(DocumentRepository documentRepository, UserRepository userRepository) {
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<UserSummaryResponse> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .map(u -> new UserSummaryResponse(u.getId(), u.getName(), u.getEmail(), u.getRole()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getAllDocuments(int page, int size,
                                                  Document.Status status,
                                                  String fileType) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("uploadedAt").descending());
        Page<Document> documents;

        boolean hasFileType = fileType != null && !fileType.isBlank();
        if (status != null && hasFileType) {
            documents = documentRepository.findByStatusAndFileTypeContainingIgnoreCase(status, fileType, pageable);
        } else if (status != null) {
            documents = documentRepository.findByStatus(status, pageable);
        } else if (hasFileType) {
            documents = documentRepository.findByFileTypeContainingIgnoreCase(fileType, pageable);
        } else {
            documents = documentRepository.findAll(pageable);
        }

        return documents.map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getFailedDocuments(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("uploadedAt").descending());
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
    public void retryDocument(String idOrDocumentId) {
        Document document = findByIdOrDocumentId(idOrDocumentId);

        if (document.getStatus() != Document.Status.FAILED) {
            throw new RuntimeException("Only failed documents can be retried");
        }

        document.setStatus(Document.Status.PENDING);
        document.setErrorMessage(null);
        document.setTextractJobId(null);
        document.setRetryCount(document.getRetryCount() + 1);
        documentRepository.save(document);
    }

    private Document findByIdOrDocumentId(String idOrDocumentId) {
        return documentRepository.findByDocumentId(idOrDocumentId)
                .orElseGet(() -> {
                    try {
                        Long id = Long.parseLong(idOrDocumentId);
                        return documentRepository.findById(id)
                                .orElseThrow(() -> new RuntimeException("Document not found"));
                    } catch (NumberFormatException ex) {
                        throw new RuntimeException("Document not found");
                    }
                });
    }

    @Transactional(readOnly = true)
    public DashboardStats getDashboardStats() {
        long totalUsers = userRepository.count();
        long totalDocuments = documentRepository.count();
        long pendingDocuments = documentRepository.countByStatus(Document.Status.PENDING);
        long processingDocuments = documentRepository.countByStatus(Document.Status.PROCESSING);
        long completedDocuments = documentRepository.countByStatus(Document.Status.COMPLETED);
        long failedDocuments = documentRepository.countByStatus(Document.Status.FAILED);

        return new DashboardStats(
                totalUsers,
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
        return new DocumentResponse(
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
    }
}
