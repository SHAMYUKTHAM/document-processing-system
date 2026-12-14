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
    Optional<Document> findByS3Key(String s3Key);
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
                d.lastProcessingAttemptAt = :startedAt,
                d.processingAttempts = d.processingAttempts + 1,
                d.nextRetryAt = null,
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
                d.nextRetryAt = :nextRetryAt,
                d.version = d.version + 1
            WHERE d.documentId = :documentId
              AND d.status = com.documentprocessor.entity.Document.Status.PROCESSING
            """)
    int markFailedWithRetrySchedule(@Param("documentId") String documentId,
                                    @Param("errorMessage") String errorMessage,
                                    @Param("nextRetryAt") LocalDateTime nextRetryAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Document d
            SET d.status = com.documentprocessor.entity.Document.Status.FAILED,
                d.errorMessage = :errorMessage,
                d.nextRetryAt = null,
                d.version = d.version + 1
            WHERE d.documentId = :documentId
              AND d.status = com.documentprocessor.entity.Document.Status.PROCESSING
            """)
    int markFailedIfProcessing(@Param("documentId") String documentId, @Param("errorMessage") String errorMessage);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Document d
            SET d.status = com.documentprocessor.entity.Document.Status.FAILED,
                d.errorMessage = :errorMessage,
                d.dlqMoved = true,
                d.nextRetryAt = null,
                d.version = d.version + 1
            WHERE d.documentId = :documentId
              AND d.status <> com.documentprocessor.entity.Document.Status.COMPLETED
            """)
    int markMovedToDlq(@Param("documentId") String documentId, @Param("errorMessage") String errorMessage);

    @Query("""
            SELECT d FROM Document d
            WHERE d.status = com.documentprocessor.entity.Document.Status.FAILED
              AND d.dlqMoved = false
              AND d.retryCount < :maxRetries
              AND d.nextRetryAt IS NOT NULL
              AND d.nextRetryAt <= :now
            ORDER BY d.nextRetryAt ASC
            """)
    List<Document> findRetryEligibleDocuments(@Param("maxRetries") int maxRetries, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Document d
            SET d.status = com.documentprocessor.entity.Document.Status.PENDING,
                d.errorMessage = null,
                d.textractJobId = null,
                d.processedAt = null,
                d.detectedDocumentType = null,
                d.classificationConfidence = null,
                d.nextRetryAt = null,
                d.retryCount = d.retryCount + 1,
                d.version = d.version + 1
            WHERE d.id = :id
              AND d.status = com.documentprocessor.entity.Document.Status.FAILED
              AND d.dlqMoved = false
              AND d.retryCount < :maxRetries
              AND d.nextRetryAt IS NOT NULL
              AND d.nextRetryAt <= :now
            """)
    int claimForScheduledRetry(@Param("id") Long id, @Param("maxRetries") int maxRetries, @Param("now") LocalDateTime now);
}
