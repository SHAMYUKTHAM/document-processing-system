package com.documentprocessor.repository;

import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.Document.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentRepository extends JpaRepository<Document, Long> {
    Optional<Document> findByDocumentId(String documentId);
    List<Document> findByUserId(Long userId);
    Page<Document> findByUserId(Long userId, Pageable pageable);
    List<Document> findTop10ByUserIdOrderByUploadedAtDesc(Long userId);
    Page<Document> findByStatus(Status status, Pageable pageable);
    Page<Document> findByFileTypeContainingIgnoreCase(String fileType, Pageable pageable);
    Page<Document> findByStatusAndFileTypeContainingIgnoreCase(Status status, String fileType, Pageable pageable);
    Page<Document> findByUserIdAndStatus(Long userId, Status status, Pageable pageable);
    List<Document> findByStatusAndRetryCountGreaterThanEqual(Status status, Integer retryCount);
    List<Document> findByStatusAndTextractJobIdNotNull(Status status);
    Optional<Document> findByTextractJobId(String textractJobId);
    boolean existsByDocumentId(String documentId);
    Page<Document> findByFileNameContainingIgnoreCase(String fileName, Pageable pageable);

    long countByStatus(Status status);
    long countByUserId(Long userId);
    long countByUserIdAndStatus(Long userId, Status status);
}
