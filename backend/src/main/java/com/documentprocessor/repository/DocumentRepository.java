package com.documentprocessor.repository;

import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.Document.Status;
import com.documentprocessor.entity.DocumentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentRepository extends JpaRepository<Document, Long>, JpaSpecificationExecutor<Document> {
    Optional<Document> findByDocumentId(String documentId);
    List<Document> findByUserId(Long userId);
    Page<Document> findByUserId(Long userId, Pageable pageable);

    @Query("""
            SELECT d FROM Document d
            WHERE d.user.id = :userId
              AND (d.detectedDocumentType = :documentType
                   OR (d.detectedDocumentType IS NULL AND d.requestedDocumentType = :documentType))
            """)
    Page<Document> findByUserIdAndEffectiveDocumentType(
            @Param("userId") Long userId,
            @Param("documentType") DocumentType documentType,
            Pageable pageable);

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

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Document d
            SET d.status = com.documentprocessor.entity.Document.Status.PROCESSING,
                d.processedAt = :startedAt,
                d.version = d.version + 1
            WHERE d.documentId = :documentId
              AND d.status = com.documentprocessor.entity.Document.Status.PENDING
            """)
    int claimForProcessing(@Param("documentId") String documentId, @Param("startedAt") LocalDateTime startedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Document d
            SET d.status = com.documentprocessor.entity.Document.Status.FAILED,
                d.errorMessage = :errorMessage,
                d.version = d.version + 1
            WHERE d.documentId = :documentId
              AND d.status = com.documentprocessor.entity.Document.Status.PROCESSING
            """)
    int markFailedIfProcessing(@Param("documentId") String documentId, @Param("errorMessage") String errorMessage);
}
