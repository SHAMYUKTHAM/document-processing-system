package com.documentprocessor.controller;

import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.UploadUrlResponse;
import com.documentprocessor.service.DocumentService;
import com.documentprocessor.security.JwtService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/documents")
@Validated
public class DocumentController {

    private final DocumentService documentService;
    private final JwtService jwtService;

    public DocumentController(DocumentService documentService, JwtService jwtService) {
        this.documentService = documentService;
        this.jwtService = jwtService;
    }

    @PostMapping("/upload-url")
    public ResponseEntity<UploadUrlResponse> generateUploadUrl(
            @RequestHeader("Authorization") String authHeader,
            @RequestParam String fileName,
            @RequestParam String fileType,
            @RequestParam long fileSize
    ) {
        String email = extractEmail(authHeader);
        UploadUrlResponse response = documentService.generateUploadUrl(email, fileName, fileType, fileSize);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{documentId}/confirm-upload")
    public ResponseEntity<Void> confirmUpload(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        documentService.confirmUpload(email, documentId);
        return ResponseEntity.ok().build();
    }

    @GetMapping
    public ResponseEntity<?> getUserDocuments(
            @RequestHeader("Authorization") String authHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        String email = extractEmail(authHeader);
        var documents = documentService.getUserDocuments(email, page, size);
        return ResponseEntity.ok(documents);
    }

    @GetMapping("/{documentId}")
    public ResponseEntity<DocumentResponse> getDocument(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        DocumentResponse response = documentService.getDocumentById(email, documentId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{documentId}/status")
    public ResponseEntity<DocumentResponse> getStatus(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        DocumentResponse response = documentService.getDocumentStatus(email, documentId);
        return ResponseEntity.ok(response);
    }

    private String extractEmail(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            return jwtService.extractEmail(token);
        }
        throw new RuntimeException("Invalid authorization header");
    }
}