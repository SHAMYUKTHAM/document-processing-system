package com.documentprocessor.dto;

import java.util.List;
import java.util.Map;

/**
 * Operational monitoring snapshot for the admin dashboard.
 * Deliberately excludes internal queue URLs, ARNs, credentials, or PII.
 */
public record AdminMonitoringResponse(
        long pendingCount,
        long processingCount,
        long completedCount,
        long failedCount,
        long dlqCount,
        long scheduledRetryCount,
        Map<String, Long> metrics,
        List<DocumentResponse> attentionDocuments
) {
}
