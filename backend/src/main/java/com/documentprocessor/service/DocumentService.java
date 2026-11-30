package com.documentprocessor.service;

import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.UploadUrlResponse;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.User;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final S3Service s3Service;

    @Value("${app.aws.s3.bucket}")
    private String bucketName;

    private final SecureRandom secureRandom = new SecureRandom();

    public DocumentService(DocumentRepository documentRepository,
                           UserRepository userRepository,
                           S3Service s3Service) {
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.s3Service = s3Service;
    }

    @Transactional
    public UploadUrlResponse generateUploadUrl(String email, String originalFileName, String fileType, Long fileSize) {
        User user = getCurrentUser(email);

        String documentId = generateDocumentId();
        String s3Key = "uploads/" + documentId + "/" + originalFileName;

        String uploadUrl = s3Service.generatePresignedPutUrl(s3Key, fileSize);

        Document document = Document.builder()
                .documentId(documentId)
                .user(user)
                .fileName(originalFileName)
                .fileType(fileType)
                .fileSize(fileSize)
                .s3Bucket(bucketName)
                .s3Key(s3Key)
                .status(Document.Status.PENDING)
                .uploadedAt(LocalDateTime.now())
                .retryCount(0)
                .build();

        documentRepository.save(document);

        return new UploadUrlResponse(uploadUrl, documentId, s3Key);
    }

    private String generateDocumentId() {
        String prefix = "DOC";
        String randomPart = String.format("%06d", secureRandom.nextInt(1000000));
        String uuidPart = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return prefix + randomPart + "_" + uuidPart;
    }

    @Transactional
    public void confirmUpload(String email, String documentId) {
        User user = getCurrentUser(email);

        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        if (!s3Service.objectExists(document.getS3Key())) {
            throw new RuntimeException("File not found in S3");
        }

        document.setStatus(Document.Status.PENDING);
        documentRepository.save(document);
    }

    @Transactional(readOnly = true)
    public DocumentResponse getDocumentById(String email, String documentId) {
        User user = getCurrentUser(email);

        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId()) && !user.isAdmin()) {
            throw new RuntimeException("Access denied");
        }

        return mapToResponse(document);
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getUserDocuments(String email, int page, int size) {
        User user = getCurrentUser(email);
        Pageable pageable = PageRequest.of(page, size, Sort.by("uploadedAt").descending());
        Page<Document> documents = documentRepository.findByUserId(user.getId(), pageable);
        return documents.map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public DocumentResponse getDocumentStatus(String email, String documentId) {
        User user = getCurrentUser(email);

        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        return mapToResponse(document);
    }

    private User getCurrentUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private DocumentResponse mapToResponse(Document document) {
        if (document == null) {
            return null;
        }
        DocumentResponse response = new DocumentResponse(
                document.getId(),
                document.getDocumentId(),
                document.getFileName(),
                document.getFileType(),
                document.getFileSize(),
                document.getS3Bucket(),
                document.getS3Key(),
                document.getStatus(),
                document.getErrorMessage(),
                document.getRetryCount(),
                document.getTextractJobId(),
                document.getUploadedAt(),
                document.getProcessedAt(),
                document.getCreatedAt(),
                document.getUpdatedAt()
        );

        return response;
    }
}