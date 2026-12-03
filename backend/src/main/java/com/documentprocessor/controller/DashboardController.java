package com.documentprocessor.controller;

import com.documentprocessor.dto.DashboardStats;
import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.security.JwtService;
import com.documentprocessor.service.DocumentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DocumentService documentService;
    private final JwtService jwtService;

    public DashboardController(DocumentService documentService, JwtService jwtService) {
        this.documentService = documentService;
        this.jwtService = jwtService;
    }

    @GetMapping("/statistics")
    public ResponseEntity<DashboardStats> getStatistics(
            @RequestHeader("Authorization") String authHeader
    ) {
        String email = extractEmail(authHeader);
        return ResponseEntity.ok(documentService.getUserDashboardStats(email));
    }

    @GetMapping("/recent-documents")
    public ResponseEntity<List<DocumentResponse>> getRecentDocuments(
            @RequestHeader("Authorization") String authHeader
    ) {
        String email = extractEmail(authHeader);
        return ResponseEntity.ok(documentService.getRecentUserDocuments(email));
    }

    private String extractEmail(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return jwtService.extractEmail(authHeader.substring(7));
        }
        throw new RuntimeException("Invalid authorization header");
    }
}
