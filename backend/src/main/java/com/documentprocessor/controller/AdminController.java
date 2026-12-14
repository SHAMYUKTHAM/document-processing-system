package com.documentprocessor.controller;

import com.documentprocessor.dto.DashboardStats;
import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.DocumentResultResponse;
import com.documentprocessor.dto.UserSummaryResponse;
import com.documentprocessor.entity.Document.Status;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.service.AdminService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserSummaryResponse>> getAllUsers() {
        return ResponseEntity.ok(adminService.getAllUsers());
    }

    @GetMapping({"/dashboard", "/statistics"})
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DashboardStats> getDashboardStats() {
        return ResponseEntity.ok(adminService.getDashboardStats());
    }

    @GetMapping("/documents")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<DocumentResponse>> getAllDocuments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) Status status,
            @RequestParam(required = false) String fileType,
            @RequestParam(required = false) DocumentType documentType
    ) {
        return ResponseEntity.ok(adminService.getAllDocuments(page, size, status, fileType, documentType));
    }

    @GetMapping("/documents/failed")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<DocumentResponse>> getFailedDocuments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(adminService.getFailedDocuments(page, size));
    }

    @GetMapping("/documents/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DocumentResponse> getDocumentById(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getDocumentById(id));
    }

    @GetMapping("/documents/{id}/result")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DocumentResultResponse> getDocumentResult(@PathVariable String id) {
        return ResponseEntity.ok(adminService.getDocumentResult(id));
    }

    @PostMapping("/documents/{id}/retry")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> retryFailedDocument(@PathVariable String id) {
        adminService.retryDocument(id);
        return ResponseEntity.ok().build();
    }
}
