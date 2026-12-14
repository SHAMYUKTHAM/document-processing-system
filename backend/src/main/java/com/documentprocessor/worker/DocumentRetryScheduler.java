package com.documentprocessor.worker;

import com.documentprocessor.entity.Document;
import com.documentprocessor.repository.DocumentRepository;
import com.documentprocessor.service.DocumentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Periodically claims FAILED documents whose exponential backoff nextRetryAt timestamp
 * has elapsed and re-queues them safely using an atomic DB transition so multiple
 * backend instances never double-schedule the same retry.
 */
@Component
public class DocumentRetryScheduler {

    private static final Logger logger = LoggerFactory.getLogger(DocumentRetryScheduler.class);

    private final DocumentRepository documentRepository;
    private final DocumentService documentService;

    @Value("${app.processing.max-retries:3}")
    private int maxRetries = 3;

    public DocumentRetryScheduler(DocumentRepository documentRepository,
                                  DocumentService documentService) {
        this.documentRepository = documentRepository;
        this.documentService = documentService;
    }

    @Scheduled(fixedDelayString = "${app.processing.scheduler-fixed-delay-ms:30000}")
    public int retryEligibleFailedDocuments() {
        LocalDateTime now = LocalDateTime.now();
        List<Document> candidates = documentRepository.findRetryEligibleDocuments(maxRetries, now);

        int scheduled = 0;
        for (Document doc : candidates) {
            try {
                if (documentService.claimAndScheduleRetry(doc.getId(), maxRetries)) {
                    scheduled++;
                }
            } catch (Exception ex) {
                logger.warn("Failed to enqueue scheduled retry for documentId={}: {}",
                        doc.getDocumentId(), ex.getMessage());
            }
        }
        if (scheduled > 0) {
            logger.info("Scheduled automatic retry for {} failed document(s)", scheduled);
        }
        return scheduled;
    }
}
