package com.documentprocessor.controller;

import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.entity.Document.Status;
import com.documentprocessor.service.AdminService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminService.DashboardStats> getDashboardStats() {
        AdminService.DashboardStats stats = adminService.getDashboardStats();
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/documents")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<DocumentResponse>> getAllDocuments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Status status,
            @RequestParam(required = false) String fileType
    ) {
        Page<DocumentResponse> documents = adminService.getAllDocuments(page, size, status, fileType);
        return ResponseEntity.ok(documents);
    }

    @GetMapping("/documents/failed")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<DocumentResponse>> getFailedDocuments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        Page<DocumentResponse> documents = adminService.getFailedDocuments(page, size);
        return ResponseEntity.ok(documents);
    }

    @GetMapping("/documents/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DocumentResponse> getDocumentById(@PathVariable Long id) {
        DocumentResponse document = adminService.getDocumentById(id);
        return ResponseEntity.ok(document);
    }

    @PostMapping("/documents/{id}/retry")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> retryFailedDocument(@PathVariable Long id) {
        adminService.retryDocument(id);
        return ResponseEntity.ok().build();
    }
}