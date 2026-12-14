package com.documentprocessor.controller;

import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.DocumentResultResponse;
import com.documentprocessor.dto.UploadUrlRequest;
import com.documentprocessor.dto.UploadUrlResponse;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.security.JwtService;
import com.documentprocessor.service.DocumentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/documents")
@Validated
public class DocumentController {

    private static final String DOC_ID_REGEX = "^[A-Za-z0-9_-]{2,100}$";
    private static final int MAX_PAGE_SIZE = 100;

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService, JwtService ignoredJwtService) {
        this.documentService = documentService;
    }

    @PostMapping("/upload-url")
    public ResponseEntity<UploadUrlResponse> generateUploadUrl(
            Authentication authentication,
            @Valid @RequestBody UploadUrlRequest request
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        UploadUrlResponse response = documentService.generateUploadUrl(
                email, request.fileName(), request.fileType(), request.fileSize(), request.documentType());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{documentId}/confirm-upload")
    public ResponseEntity<Void> confirmUpload(
            Authentication authentication,
            @PathVariable @Pattern(regexp = DOC_ID_REGEX, message = "Invalid document identifier") String documentId
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        documentService.confirmUpload(email, documentId);
        return ResponseEntity.ok().build();
    }

    @GetMapping
    public ResponseEntity<Page<DocumentResponse>> getUserDocuments(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) DocumentType documentType
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        return ResponseEntity.ok(documentService.getUserDocuments(email, safePage, safeSize, documentType));
    }

    @GetMapping("/{documentId}")
    public ResponseEntity<DocumentResponse> getDocument(
            Authentication authentication,
            @PathVariable @Pattern(regexp = DOC_ID_REGEX, message = "Invalid document identifier") String documentId
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        return ResponseEntity.ok(documentService.getDocumentById(email, documentId));
    }

    @GetMapping("/{documentId}/status")
    public ResponseEntity<DocumentResponse> getStatus(
            Authentication authentication,
            @PathVariable @Pattern(regexp = DOC_ID_REGEX, message = "Invalid document identifier") String documentId
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        return ResponseEntity.ok(documentService.getDocumentStatus(email, documentId));
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> deleteDocument(
            Authentication authentication,
            @PathVariable @Pattern(regexp = DOC_ID_REGEX, message = "Invalid document identifier") String documentId
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        documentService.deleteDocument(email, documentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{documentId}/download")
    public ResponseEntity<Map<String, String>> downloadDocument(
            Authentication authentication,
            @PathVariable @Pattern(regexp = DOC_ID_REGEX, message = "Invalid document identifier") String documentId
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        String downloadUrl = documentService.getDownloadUrl(email, documentId);
        return ResponseEntity.ok(Map.of("downloadUrl", downloadUrl));
    }

    @PostMapping("/{documentId}/retry")
    public ResponseEntity<Void> retryDocument(
            Authentication authentication,
            @PathVariable @Pattern(regexp = DOC_ID_REGEX, message = "Invalid document identifier") String documentId
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        documentService.retryDocument(email, documentId);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{documentId}/result")
    public ResponseEntity<DocumentResultResponse> getDocumentResult(
            Authentication authentication,
            @PathVariable @Pattern(regexp = DOC_ID_REGEX, message = "Invalid document identifier") String documentId
    ) {
        String email = resolveAuthenticatedEmail(authentication);
        return ResponseEntity.ok(documentService.getDocumentResult(email, documentId));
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
