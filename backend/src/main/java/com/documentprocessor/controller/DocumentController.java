package com.documentprocessor.controller;

import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.DocumentResultResponse;
import com.documentprocessor.dto.UploadUrlRequest;
import com.documentprocessor.dto.UploadUrlResponse;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.security.JwtService;
import com.documentprocessor.service.DocumentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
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
            @Valid @RequestBody UploadUrlRequest request
    ) {
        String email = extractEmail(authHeader);
        UploadUrlResponse response = documentService.generateUploadUrl(
                email, request.fileName(), request.fileType(), request.fileSize(), request.documentType());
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
    public ResponseEntity<Page<DocumentResponse>> getUserDocuments(
            @RequestHeader("Authorization") String authHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) DocumentType documentType
    ) {
        String email = extractEmail(authHeader);
        return ResponseEntity.ok(documentService.getUserDocuments(email, page, size, documentType));
    }

    @GetMapping("/{documentId}")
    public ResponseEntity<DocumentResponse> getDocument(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        return ResponseEntity.ok(documentService.getDocumentById(email, documentId));
    }

    @GetMapping("/{documentId}/status")
    public ResponseEntity<DocumentResponse> getStatus(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        return ResponseEntity.ok(documentService.getDocumentStatus(email, documentId));
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> deleteDocument(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        documentService.deleteDocument(email, documentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{documentId}/download")
    public ResponseEntity<Map<String, String>> downloadDocument(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        String downloadUrl = documentService.getDownloadUrl(email, documentId);
        return ResponseEntity.ok(Map.of("downloadUrl", downloadUrl));
    }

    @PostMapping("/{documentId}/retry")
    public ResponseEntity<Void> retryDocument(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        documentService.retryDocument(email, documentId);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{documentId}/result")
    public ResponseEntity<DocumentResultResponse> getDocumentResult(
            @RequestHeader("Authorization") String authHeader,
            @PathVariable String documentId
    ) {
        String email = extractEmail(authHeader);
        return ResponseEntity.ok(documentService.getDocumentResult(email, documentId));
    }

    private String extractEmail(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            return jwtService.extractEmail(token);
        }
        throw new RuntimeException("Invalid authorization header");
    }
}
