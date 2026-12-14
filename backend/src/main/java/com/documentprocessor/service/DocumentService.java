package com.documentprocessor.service;

import com.documentprocessor.dto.DashboardStats;
import com.documentprocessor.dto.DocumentClassificationResult;
import com.documentprocessor.dto.DocumentResponse;
import com.documentprocessor.dto.DocumentResultResponse;
import com.documentprocessor.dto.ProcessingEvent;
import com.documentprocessor.dto.UploadUrlResponse;
import com.documentprocessor.dto.extraction.ExtractionResult;
import com.documentprocessor.entity.Document;
import com.documentprocessor.entity.DocumentResult;
import com.documentprocessor.entity.DocumentType;
import com.documentprocessor.entity.ExtractionStatus;
import com.documentprocessor.entity.User;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.repository.DocumentResultRepository;
import com.documentprocessor.repository.UserRepository;
import com.documentprocessor.service.extraction.StructuredExtractionService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class DocumentService {

    private static final Logger logger = LoggerFactory.getLogger(DocumentService.class);

    private final DocumentRepository documentRepository;
    private final DocumentResultRepository documentResultRepository;
    private final UserRepository userRepository;
    private final S3Service s3Service;
    private final SqsTemplate sqsTemplate;
    private final DocumentClassificationService classificationService;
    private final StructuredExtractionService structuredExtractionService;
    private final ObjectMapper objectMapper;

    @Value("${app.aws.s3.bucket}")
    private String bucketName;

    @Value("${app.aws.sqs.processing-queue-url:}")
    private String processingQueueUrl;

    @Value("${app.aws.sqs.listener.enabled:true}")
    private boolean sqsEnabled;

    @Value("${app.upload.max-file-size-bytes:52428800}")
    private long maxFileSizeBytes = 52_428_800L;

    @Value("${app.upload.allowed-content-types:application/pdf,image/png,image/jpeg,image/jpg}")
    private List<String> allowedContentTypes = List.of(
            "application/pdf",
            "image/png",
            "image/jpeg",
            "image/jpg"
    );

    private final SecureRandom secureRandom = new SecureRandom();

    public DocumentService(DocumentRepository documentRepository,
                           DocumentResultRepository documentResultRepository,
                           UserRepository userRepository,
                           S3Service s3Service,
                           SqsTemplate sqsTemplate) {
        this(documentRepository, documentResultRepository, userRepository, s3Service, sqsTemplate,
                new DocumentClassificationService(),
                StructuredExtractionService.createDefault(new ObjectMapper()),
                new ObjectMapper());
    }

    public DocumentService(DocumentRepository documentRepository,
                           DocumentResultRepository documentResultRepository,
                           UserRepository userRepository,
                           S3Service s3Service,
                           SqsTemplate sqsTemplate,
                           DocumentClassificationService classificationService) {
        this(documentRepository, documentResultRepository, userRepository, s3Service, sqsTemplate,
                classificationService,
                StructuredExtractionService.createDefault(new ObjectMapper()),
                new ObjectMapper());
    }

    @Autowired
    public DocumentService(DocumentRepository documentRepository,
                           DocumentResultRepository documentResultRepository,
                           UserRepository userRepository,
                           S3Service s3Service,
                           SqsTemplate sqsTemplate,
                           DocumentClassificationService classificationService,
                           StructuredExtractionService structuredExtractionService,
                           ObjectMapper objectMapper) {
        this.documentRepository = documentRepository;
        this.documentResultRepository = documentResultRepository;
        this.userRepository = userRepository;
        this.s3Service = s3Service;
        this.sqsTemplate = sqsTemplate;
        this.classificationService = classificationService;
        this.structuredExtractionService = structuredExtractionService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public UploadUrlResponse generateUploadUrl(String email, String originalFileName, String fileType, Long fileSize) {
        return generateUploadUrl(email, originalFileName, fileType, fileSize, DocumentType.AUTO);
    }

    @Transactional
    public UploadUrlResponse generateUploadUrl(String email,
                                               String originalFileName,
                                               String fileType,
                                               Long fileSize,
                                               DocumentType requestedDocumentType) {
        String sanitizedFileName = validateFileName(originalFileName);
        String normalizedFileType = validateContentType(fileType);
        long validatedSize = validateFileSize(fileSize);
        DocumentType resolvedDocumentType = validateRequestedDocumentType(requestedDocumentType);

        User user = getCurrentUser(email);

        String documentId = generateDocumentId();
        String s3Key = "uploads/" + documentId + "/" + sanitizedFileName;

        String uploadUrl = s3Service.generatePresignedPutUrl(s3Key, normalizedFileType, validatedSize);

        Document document = Document.builder()
                .documentId(documentId)
                .user(user)
                .fileName(sanitizedFileName)
                .fileType(normalizedFileType)
                .fileSize(validatedSize)
                .s3Bucket(bucketName)
                .s3Key(s3Key)
                .status(Document.Status.PENDING)
                .requestedDocumentType(resolvedDocumentType)
                .uploadedAt(LocalDateTime.now())
                .retryCount(0)
                .build();

        documentRepository.save(document);

        return new UploadUrlResponse(uploadUrl, documentId, s3Key);
    }

    private String validateFileName(String originalFileName) {
        if (originalFileName == null || originalFileName.isBlank()) {
            throw new IllegalArgumentException("File name is required");
        }
        String trimmed = originalFileName.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("File name cannot exceed 255 characters");
        }
        if (trimmed.contains("..") || trimmed.contains("/") || trimmed.contains("\\")) {
            throw new IllegalArgumentException("File name contains invalid path characters");
        }
        return trimmed;
    }

    private String validateContentType(String fileType) {
        if (fileType == null || fileType.isBlank()) {
            throw new IllegalArgumentException("File type is required");
        }
        String normalized = fileType.trim().toLowerCase(Locale.ROOT);
        Set<String> allowed = allowedContentTypes.stream()
                .filter(type -> type != null && !type.isBlank())
                .map(type -> type.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        if (!allowed.contains(normalized)) {
            throw new IllegalArgumentException(
                    "Unsupported file type '" + fileType + "'. Allowed types: application/pdf, image/png, image/jpeg, image/jpg"
            );
        }
        return normalized;
    }

    private long validateFileSize(Long fileSize) {
        if (fileSize == null || fileSize <= 0) {
            throw new IllegalArgumentException("File size must be positive");
        }
        if (fileSize > maxFileSizeBytes) {
            throw new IllegalArgumentException(
                    "File size exceeds maximum allowed limit of " + maxFileSizeBytes + " bytes (50 MB)"
            );
        }
        return fileSize;
    }

    private DocumentType validateRequestedDocumentType(DocumentType requestedDocumentType) {
        if (requestedDocumentType == null) {
            return DocumentType.AUTO;
        }
        if (requestedDocumentType == DocumentType.OTHER) {
            throw new IllegalArgumentException(
                    "Invalid documentType 'OTHER'. Supported upload values: AUTO, INVOICE, RESUME, MARKSHEET"
            );
        }
        return requestedDocumentType;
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
            throw new AccessDeniedException("Access denied");
        }

        if (!s3Service.objectExists(document.getS3Key())) {
            throw new RuntimeException("File not found in S3");
        }

        document.setStatus(Document.Status.PENDING);
        documentRepository.save(document);

        enqueueProcessingEvent(document);
    }

    public void enqueueProcessingEvent(Document document) {
        if (!sqsEnabled || processingQueueUrl == null || processingQueueUrl.isBlank()) {
            logger.info("SQS dispatch skipped for document {} (sqsEnabled={})", document.getDocumentId(), sqsEnabled);
            return;
        }
        ProcessingEvent event = new ProcessingEvent(
                document.getDocumentId(),
                document.getS3Bucket(),
                document.getS3Key(),
                document.getFileType()
        );
        sqsTemplate.send(to -> to.queue(processingQueueUrl).payload(event));
        logger.info("Enqueued SQS processing event for document {}", document.getDocumentId());
    }

    @Transactional(readOnly = true)
    public DocumentResponse getDocumentById(String email, String documentId) {
        User user = getCurrentUser(email);

        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId()) && !user.isAdmin()) {
            throw new AccessDeniedException("Access denied");
        }

        return mapToResponse(document);
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getUserDocuments(String email, int page, int size) {
        return getUserDocuments(email, page, size, null);
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> getUserDocuments(String email, int page, int size, DocumentType documentType) {
        User user = getCurrentUser(email);
        Pageable pageable = PageRequest.of(page, size, Sort.by("uploadedAt").descending());
        Page<Document> documents = (documentType != null)
                ? documentRepository.findByUserIdAndEffectiveDocumentType(user.getId(), documentType, pageable)
                : documentRepository.findByUserId(user.getId(), pageable);
        return documents.map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public DocumentResponse getDocumentStatus(String email, String documentId) {
        User user = getCurrentUser(email);

        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId()) && !user.isAdmin()) {
            throw new AccessDeniedException("Access denied");
        }

        return mapToResponse(document);
    }

    @Transactional
    public void deleteDocument(String email, String documentId) {
        User user = getCurrentUser(email);
        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId()) && !user.isAdmin()) {
            throw new AccessDeniedException("Access denied");
        }

        if (s3Service.objectExists(document.getS3Key())) {
            s3Service.deleteObject(document.getS3Key());
        }

        documentResultRepository.deleteByDocumentId(document.getId());
        documentRepository.delete(document);
    }

    @Transactional(readOnly = true)
    public String getDownloadUrl(String email, String documentId) {
        User user = getCurrentUser(email);
        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId()) && !user.isAdmin()) {
            throw new AccessDeniedException("Access denied");
        }

        return s3Service.generatePresignedGetUrl(document.getS3Key()).url().toString();
    }

    @Transactional
    public void retryDocument(String email, String documentId) {
        User user = getCurrentUser(email);
        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId()) && !user.isAdmin()) {
            throw new AccessDeniedException("Access denied");
        }

        resetDocumentForRetry(document);
    }

    @Transactional
    public void resetDocumentForRetry(Document document) {
        if (document.getStatus() != Document.Status.FAILED) {
            throw new RuntimeException("Only failed documents can be retried");
        }

        document.setStatus(Document.Status.PENDING);
        document.setErrorMessage(null);
        document.setTextractJobId(null);
        document.setProcessedAt(null);
        document.setDetectedDocumentType(null);
        document.setClassificationConfidence(null);
        document.setRetryCount(document.getRetryCount() + 1);
        documentRepository.save(document);

        enqueueProcessingEvent(document);
    }

    /**
     * Atomically transitions a PENDING document to PROCESSING so concurrent workers
     * cannot claim and execute the same document simultaneously.
     */
    @Transactional
    public boolean claimForProcessing(String documentId) {
        return documentRepository.claimForProcessing(documentId, LocalDateTime.now()) == 1;
    }

    @Transactional
    public void attachTextractJobId(String documentId, String jobId) {
        Document current = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));
        if (current.getStatus() == Document.Status.PROCESSING) {
            current.setTextractJobId(jobId);
            documentRepository.save(current);
        }
    }

    /**
     * Safely marks a PROCESSING document as FAILED without ever overwriting
     * an already COMPLETED or retried PENDING document.
     */
    @Transactional
    public boolean markProcessingFailed(String documentId, String errorMessage) {
        String safeMessage = errorMessage;
        if (safeMessage != null && safeMessage.length() > 250) {
            safeMessage = safeMessage.substring(0, 250);
        }
        return documentRepository.markFailedIfProcessing(documentId, safeMessage) == 1;
    }

    /**
     * Re-fetches the current Document entity inside the transaction, classifies OCR text,
     * upserts DocumentResult safely, and marks COMPLETED only after persistence succeeds.
     */
    @Transactional
    public DocumentClassificationResult saveClassifiedResult(Document document, String extractedText) {
        if (document == null) {
            throw new IllegalArgumentException("Document must not be null");
        }
        return saveClassifiedResult(document.getDocumentId(), extractedText);
    }

    @Transactional
    public DocumentClassificationResult saveClassifiedResult(String documentId, String extractedText) {
        Document current = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (current.getStatus() == Document.Status.COMPLETED) {
            var existingSummary = classificationService.summarizePersisted(
                    current.getStatus(),
                    current.getRequestedDocumentType(),
                    current.getDetectedDocumentType(),
                    current.getClassificationConfidence()
            );
            return new DocumentClassificationResult(
                    current.getDetectedDocumentType() != null ? current.getDetectedDocumentType() : DocumentType.OTHER,
                    current.getClassificationConfidence() != null ? current.getClassificationConfidence() : 0.0,
                    List.of(),
                    existingSummary.classificationReason(),
                    existingSummary.requiresManualReview()
            );
        }

        if (current.getStatus() == Document.Status.FAILED) {
            throw new IllegalStateException("Document is already FAILED; retry required before completing");
        }

        String safeText = extractedText != null ? extractedText : "";
        DocumentClassificationResult classification = classificationService.classifyForRequestedType(
                safeText, current.getRequestedDocumentType());

        ExtractionResult extractionResult = structuredExtractionService.extract(
                classification.detectedDocumentType(), safeText);
        String serializedMetadata = structuredExtractionService.serializeResult(extractionResult);

        DocumentResult documentResult = documentResultRepository.findByDocumentId(current.getId())
                .orElseGet(() -> DocumentResult.builder()
                        .document(current)
                        .build());

        documentResult.setExtractedText(safeText);
        documentResult.setDocumentType(classification.detectedDocumentType());
        documentResult.setSchemaVersion(extractionResult.schemaVersion());
        documentResult.setExtractionStatus(extractionResult.extractionStatus());
        documentResult.setExtractionMetadata(serializedMetadata);
        documentResultRepository.saveAndFlush(documentResult);

        current.setDetectedDocumentType(classification.detectedDocumentType());
        current.setClassificationConfidence(classification.classificationConfidence());
        current.setStatus(Document.Status.COMPLETED);
        current.setProcessedAt(LocalDateTime.now());
        current.setErrorMessage(null);
        documentRepository.saveAndFlush(current);

        return new DocumentClassificationResult(
                classification.detectedDocumentType(),
                classification.classificationConfidence(),
                classification.matchedIndicators(),
                classification.classificationReason(),
                classification.requiresManualReview() || extractionResult.requiresManualReview()
        );
    }

    @Transactional(readOnly = true)
    public DocumentResultResponse getDocumentResult(String email, String documentId) {
        User user = getCurrentUser(email);
        Document document = documentRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        if (!document.getUser().getId().equals(user.getId()) && !user.isAdmin()) {
            throw new AccessDeniedException("Access denied");
        }

        return buildDocumentResultResponse(document);
    }

    @Transactional(readOnly = true)
    public DocumentResultResponse buildDocumentResultResponse(Document document) {
        DocumentResult result = documentResultRepository.findByDocumentId(document.getId())
                .orElseThrow(() -> new RuntimeException("Extraction result not available yet"));

        DocumentType effectiveDetected = document.getDetectedDocumentType() != null
                ? document.getDetectedDocumentType()
                : result.getDocumentType();
        var summary = classificationService.summarizePersisted(
                document.getStatus(),
                document.getRequestedDocumentType(),
                effectiveDetected,
                document.getClassificationConfidence()
        );

        ParsedExtractionMetadata parsedMeta = parseExtractionMetadataSafely(result);
        boolean effectiveManualReview = summary.requiresManualReview() || parsedMeta.requiresManualReview();

        return new DocumentResultResponse(
                result.getId(),
                document.getDocumentId(),
                result.getExtractedText(),
                result.getExtractionMetadata(),
                result.getCreatedAt(),
                result.getDocumentType(),
                result.getSchemaVersion(),
                document.getRequestedDocumentType(),
                document.getDetectedDocumentType(),
                document.getClassificationConfidence(),
                effectiveManualReview,
                summary.classificationReason(),
                parsedMeta.extractionStatus(),
                parsedMeta.extractedData(),
                parsedMeta.missingFields(),
                parsedMeta.validationWarnings()
        );
    }

    private record ParsedExtractionMetadata(
            ExtractionStatus extractionStatus,
            java.util.Map<String, Object> extractedData,
            List<String> missingFields,
            List<String> validationWarnings,
            boolean requiresManualReview
    ) {}

    @SuppressWarnings("unchecked")
    private ParsedExtractionMetadata parseExtractionMetadataSafely(DocumentResult result) {
        ExtractionStatus status = result.getExtractionStatus();
        java.util.Map<String, Object> extractedData = java.util.Map.of();
        List<String> missingFields = List.of();
        List<String> validationWarnings = List.of();
        boolean metaManualReview = false;

        String raw = result.getExtractionMetadata();
        if (raw != null && !raw.isBlank() && !raw.trim().equals("{}")) {
            try {
                java.util.Map<String, Object> root = objectMapper.readValue(
                        raw, new TypeReference<java.util.Map<String, Object>>() {});
                if (status == null && root.get("extractionStatus") instanceof String s) {
                    try {
                        status = ExtractionStatus.valueOf(s);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                if (root.get("extractedData") instanceof java.util.Map<?, ?> mapObj) {
                    extractedData = (java.util.Map<String, Object>) mapObj;
                }
                if (root.get("missingFields") instanceof List<?> mfList) {
                    missingFields = mfList.stream().map(String::valueOf).toList();
                }
                if (root.get("validationWarnings") instanceof List<?> vwList) {
                    validationWarnings = vwList.stream().map(String::valueOf).toList();
                }
                if (root.get("requiresManualReview") instanceof Boolean b) {
                    metaManualReview = b;
                }
            } catch (Exception ex) {
                logger.warn("Unable to parse extractionMetadata JSON cleanly for DocumentResult {}", result.getId());
            }
        }

        return new ParsedExtractionMetadata(status, extractedData, missingFields, validationWarnings, metaManualReview);
    }

    @Transactional(readOnly = true)
    public DashboardStats getUserDashboardStats(String email) {
        User user = getCurrentUser(email);
        long userId = user.getId();
        return new DashboardStats(
                1L,
                documentRepository.countByUserId(userId),
                documentRepository.countByUserIdAndStatus(userId, Document.Status.PENDING),
                documentRepository.countByUserIdAndStatus(userId, Document.Status.PROCESSING),
                documentRepository.countByUserIdAndStatus(userId, Document.Status.COMPLETED),
                documentRepository.countByUserIdAndStatus(userId, Document.Status.FAILED)
        );
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> getRecentUserDocuments(String email) {
        User user = getCurrentUser(email);
        return documentRepository.findTop10ByUserIdOrderByUploadedAtDesc(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private User getCurrentUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private DocumentResponse mapToResponse(Document document) {
        if (document == null) {
            return null;
        }
        var summary = classificationService.summarizePersisted(
                document.getStatus(),
                document.getRequestedDocumentType(),
                document.getDetectedDocumentType(),
                document.getClassificationConfidence()
        );
        return new DocumentResponse(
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
                document.getUpdatedAt(),
                document.getRequestedDocumentType(),
                document.getDetectedDocumentType(),
                document.getClassificationConfidence(),
                summary.requiresManualReview(),
                summary.classificationReason()
        );
    }
}
