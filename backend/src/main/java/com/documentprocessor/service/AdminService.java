package com.documentprocessor.service;

import com.documentprocessor.dto.DashboardStats;
import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.DocumentResultResponse;
import com.documentprocessor.dto.UserSummaryResponse;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class AdminService {

    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final DocumentService documentService;
    private final DocumentClassificationService classificationService;

    public AdminService(DocumentRepository documentRepository,
                        UserRepository userRepository,
                        DocumentService documentService) {
        this(documentRepository, userRepository, documentService, new DocumentClassificationService());
    }

    @Autowired
    public AdminService(DocumentRepository documentRepository,
                        UserRepository userRepository,
                        DocumentService documentService,
                        DocumentClassificationService classificationService) {
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.documentService = documentService;
        this.classificationService = classificationService;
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
        return getAllDocuments(page, size, status, fileType, null);
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getAllDocuments(int page, int size,
                                                  Document.Status status,
                                                  String fileType,
                                                  DocumentType documentType) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("uploadedAt").descending());
        boolean hasFileType = fileType != null && !fileType.isBlank();

        Specification<Document> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (hasFileType) {
                String pattern = "%" + fileType.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("fileType")), pattern));
            }
            if (documentType != null) {
                predicates.add(cb.or(
                        cb.equal(root.get("detectedDocumentType"), documentType),
                        cb.and(
                                cb.isNull(root.get("detectedDocumentType")),
                                cb.equal(root.get("requestedDocumentType"), documentType)
                        )
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        return documentRepository.findAll(spec, pageable).map(this::mapToResponse);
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

    @Transactional(readOnly = true)
    public DocumentResultResponse getDocumentResult(String idOrDocumentId) {
        Document document = findByIdOrDocumentId(idOrDocumentId);
        return documentService.buildDocumentResultResponse(document);
    }

    @Transactional
    public void retryDocument(String idOrDocumentId) {
        Document document = findByIdOrDocumentId(idOrDocumentId);
        documentService.resetDocumentForRetry(document);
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
        var summary = classificationService.summarizePersisted(
                document.getStatus(),
                document.getRequestedDocumentType(),
                document.getDetectedDocumentType(),
                document.getClassificationConfidence()
        );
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
                document.getUpdatedAt(),
                document.getRequestedDocumentType(),
                document.getDetectedDocumentType(),
                document.getClassificationConfidence(),
                summary.requiresManualReview(),
                summary.classificationReason()
        );
    }
}
