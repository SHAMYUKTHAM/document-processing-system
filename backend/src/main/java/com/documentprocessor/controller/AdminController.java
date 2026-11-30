package com.documentprocessor.controller;

import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.entity.Document.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    // TODO: Implement admin service methods
    // GET /api/v1/admin/dashboard - Dashboard summary cards
    // GET /api/v1/admin/documents - All documents with filtering
    // GET /api/v1/admin/documents/failed - Failed documents only
    // POST /api/v1/admin/documents/{id}/retry - Manual retry

    @GetMapping("/documents")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<DocumentResponse>> getAllDocuments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Status status,
            @RequestParam(required = false) String fileType
    ) {
        // TODO: Implement admin document listing with filters
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(Page.empty(pageable));
    }

    @GetMapping("/documents/failed")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<DocumentResponse>> getFailedDocuments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        // TODO: Implement failed documents listing
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(Page.empty(pageable));
    }

    @PostMapping("/documents/{documentId}/retry")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> retryFailedDocument(@PathVariable String documentId) {
        // TODO: Implement manual retry
        return ResponseEntity.ok().build();
    }
}