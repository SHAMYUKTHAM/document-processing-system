package com.documentprocessor.repository;

import com.documentprocessor.entity.DocumentResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DocumentResultRepository extends JpaRepository<DocumentResult, Long> {
    Optional<DocumentResult> findByDocumentId(Long documentId);
    boolean existsByDocumentId(Long documentId);
    void deleteByDocumentId(Long documentId);
}