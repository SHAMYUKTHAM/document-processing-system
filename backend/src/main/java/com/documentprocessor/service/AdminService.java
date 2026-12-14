package com.documentprocessor.service;

import com.documentprocessor.dto.AdminMonitoringResponse;
import com.documentprocessor.dto.DashboardStats;
import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.DocumentResultResponse;
import com.documentprocessor.dto.UserSummaryResponse;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.exception.ResourceNotFoundException;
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
import java.util.Optional;

@Service
public class AdminService {

    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final DocumentService documentService;
    private final DocumentClassificationService classificationService;
    private final ProcessingMetricsService metricsService;

    public AdminService(DocumentRepository documentRepository,
                        UserRepository userRepository,
                        DocumentService documentService) {
        this(documentRepository, userRepository, documentService,
                new DocumentClassificationService(), Optional.empty());
    }

    public AdminService(DocumentRepository documentRepository,
                        UserRepository userRepository,
                        DocumentService documentService,
                        DocumentClassificationService classificationService) {
        this(documentRepository, userRepository, documentService, classificationService, Optional.empty());
    }

    @Autowired
    public AdminService(DocumentRepository documentRepository,
                        UserRepository userRepository,
                        DocumentService documentService,
                        DocumentClassificationService classificationService,
                        Optional<ProcessingMetricsService> metricsService) {
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.documentService = documentService;
        this.classificationService = classificationService;
        this.metricsService = metricsService != null
                ? metricsService.orElseGet(ProcessingMetricsService::new)
                : new ProcessingMetricsService();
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

        return documentService.mapPageToResponses(documentRepository.findAll(spec, pageable));
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getFailedDocuments(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("uploadedAt").descending());
        Page<Document> documents = documentRepository.findByStatus(Document.Status.FAILED, pageable);
        return documentService.mapPageToResponses(documents);
    }

    @Transactional(readOnly = true)
    public DocumentResponse getDocumentById(Long documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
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
                                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
                    } catch (NumberFormatException ex) {
                        throw new ResourceNotFoundException("Document not found");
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

    @Transactional(readOnly = true)
    public AdminMonitoringResponse getMonitoringSnapshot() {
        long pendingCount = documentRepository.countByStatus(Document.Status.PENDING);
        long processingCount = documentRepository.countByStatus(Document.Status.PROCESSING);
        long completedCount = documentRepository.countByStatus(Document.Status.COMPLETED);
        long failedCount = documentRepository.countByStatus(Document.Status.FAILED);

        List<Document> failedDocs = documentRepository.findByStatus(
                Document.Status.FAILED,
                PageRequest.of(0, 50, Sort.by("updatedAt").descending())
        ).getContent();

        long dlqCount = failedDocs.stream().filter(Document::isDlqMoved).count();
        long scheduledRetryCount = failedDocs.stream().filter(d -> d.getNextRetryAt() != null).count();

        List<DocumentResponse> attention = documentService.mapToResponses(
                failedDocs.stream().limit(20).toList());

        return new AdminMonitoringResponse(
                pendingCount,
                processingCount,
                completedCount,
                failedCount,
                dlqCount,
                scheduledRetryCount,
                metricsService.snapshot(),
                attention
        );
    }

    private DocumentResponse mapToResponse(Document document) {
        if (document == null) {
            return null;
        }
        return documentService.mapToResponse(document);
    }
}
