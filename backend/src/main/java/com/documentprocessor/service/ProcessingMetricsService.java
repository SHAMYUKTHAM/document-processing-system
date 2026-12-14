package com.documentprocessor.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Operational metrics and structured event logging (CloudWatch EMF/Logs compatible).
 * Logs documentId and jobId correlations only; never logs credentials, URLs, or OCR content.
 */
@Service
public class ProcessingMetricsService {

    private static final Logger logger = LoggerFactory.getLogger(ProcessingMetricsService.class);

    private final AtomicLong uploadEventsReceived = new AtomicLong(0);
    private final AtomicLong uploadEventsRejected = new AtomicLong(0);
    private final AtomicLong documentsProcessed = new AtomicLong(0);
    private final AtomicLong documentFailures = new AtomicLong(0);
    private final AtomicLong textractJobsStarted = new AtomicLong(0);
    private final AtomicLong textractJobsCompleted = new AtomicLong(0);
    private final AtomicLong textractJobsFailed = new AtomicLong(0);
    private final AtomicLong retriesTriggered = new AtomicLong(0);
    private final AtomicLong dlqMessagesReceived = new AtomicLong(0);
    private final AtomicLong totalProcessingDurationMs = new AtomicLong(0);
    private final AtomicLong lastProcessingDurationMs = new AtomicLong(0);

    public void recordUploadEventReceived(String source, String documentId) {
        long count = uploadEventsReceived.incrementAndGet();
        logger.info("[METRIC] metric=UploadEventsReceived source={} documentId={} count={}",
                source, safeId(documentId), count);
    }

    public void recordUploadEventRejected(String reason, String documentId) {
        long count = uploadEventsRejected.incrementAndGet();
        logger.warn("[METRIC] metric=UploadEventsRejected reason={} documentId={} count={}",
                reason, safeId(documentId), count);
    }

    public void recordDocumentProcessed(String documentId, long durationMs) {
        long count = documentsProcessed.incrementAndGet();
        long safeDuration = Math.max(0L, durationMs);
        totalProcessingDurationMs.addAndGet(safeDuration);
        lastProcessingDurationMs.set(safeDuration);
        logger.info("[METRIC] metric=DocumentsProcessed documentId={} durationMs={} count={}",
                safeId(documentId), safeDuration, count);
    }

    public void recordDocumentFailure(String documentId, boolean transientError) {
        long count = documentFailures.incrementAndGet();
        logger.error("[METRIC] metric=DocumentFailures documentId={} transient={} count={}",
                safeId(documentId), transientError, count);
    }

    public void recordTextractJobStarted(String documentId, String jobId, boolean notificationEnabled) {
        long count = textractJobsStarted.incrementAndGet();
        logger.info("[METRIC] metric=TextractJobsStarted documentId={} jobId={} snsNotification={} count={}",
                safeId(documentId), safeId(jobId), notificationEnabled, count);
    }

    public void recordTextractJobCompleted(String documentId, String jobId, long durationMs) {
        long count = textractJobsCompleted.incrementAndGet();
        long safeDuration = Math.max(0L, durationMs);
        logger.info("[METRIC] metric=TextractJobsCompleted documentId={} jobId={} durationMs={} count={}",
                safeId(documentId), safeId(jobId), safeDuration, count);
    }

    public void recordTextractJobFailed(String documentId, String jobId) {
        long count = textractJobsFailed.incrementAndGet();
        logger.error("[METRIC] metric=TextractJobsFailed documentId={} jobId={} count={}",
                safeId(documentId), safeId(jobId), count);
    }

    public void recordRetryTriggered(String documentId, int retryCount, String triggerType) {
        long count = retriesTriggered.incrementAndGet();
        logger.info("[METRIC] metric=RetriesTriggered documentId={} retryCount={} trigger={} count={}",
                safeId(documentId), retryCount, triggerType, count);
    }

    public void recordDlqMessage(String queueType, String documentId) {
        long count = dlqMessagesReceived.incrementAndGet();
        logger.error("[METRIC] metric=DlqMessages queueType={} documentId={} count={}",
                queueType, safeId(documentId), count);
    }

    public Map<String, Long> snapshot() {
        Map<String, Long> metrics = new LinkedHashMap<>();
        metrics.put("uploadEventsReceived", uploadEventsReceived.get());
        metrics.put("uploadEventsRejected", uploadEventsRejected.get());
        metrics.put("documentsProcessed", documentsProcessed.get());
        metrics.put("documentFailures", documentFailures.get());
        metrics.put("textractJobsStarted", textractJobsStarted.get());
        metrics.put("textractJobsCompleted", textractJobsCompleted.get());
        metrics.put("textractJobsFailed", textractJobsFailed.get());
        metrics.put("retriesTriggered", retriesTriggered.get());
        metrics.put("dlqMessagesReceived", dlqMessagesReceived.get());
        metrics.put("lastProcessingDurationMs", lastProcessingDurationMs.get());
        long processed = documentsProcessed.get();
        metrics.put("averageProcessingDurationMs",
                processed > 0 ? totalProcessingDurationMs.get() / processed : 0L);
        return metrics;
    }

    private String safeId(String value) {
        return (value == null || value.isBlank()) ? "unknown" : value;
    }
}
