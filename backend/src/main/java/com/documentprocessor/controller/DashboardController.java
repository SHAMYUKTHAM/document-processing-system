package com.documentprocessor.controller;

import com.documentprocessor.dto.DashboardStats;
import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.security.JwtService;
import com.documentprocessor.service.DocumentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DocumentService documentService;

    public DashboardController(DocumentService documentService, JwtService ignoredJwtService) {
        this.documentService = documentService;
    }

    @GetMapping("/statistics")
    public ResponseEntity<DashboardStats> getStatistics(Authentication authentication) {
        return ResponseEntity.ok(documentService.getUserDashboardStats(resolveAuthenticatedEmail(authentication)));
    }

    @GetMapping("/recent-documents")
    public ResponseEntity<List<DocumentResponse>> getRecentDocuments(Authentication authentication) {
        return ResponseEntity.ok(documentService.getRecentUserDocuments(resolveAuthenticatedEmail(authentication)));
    }

    private String resolveAuthenticatedEmail(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new BadCredentialsException("Authentication required");
        }
        return authentication.getName();
    }
}
