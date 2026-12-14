package com.documentprocessor.repository;

import com.documentprocessor.entity.DocumentResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentResultRepository extends JpaRepository<DocumentResult, Long> {
    Optional<DocumentResult> findByDocumentId(Long documentId);

    @Query("""
            SELECT dr.document.id, dr.extractionStatus
            FROM DocumentResult dr
            WHERE dr.document.id IN :documentIds
            """)
    List<Object[]> findExtractionStatusRowsByDocumentIds(@Param("documentIds") Collection<Long> documentIds);

    boolean existsByDocumentId(Long documentId);
    void deleteByDocumentId(Long documentId);
}
