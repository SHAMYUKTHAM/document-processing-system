package com.documentprocessor.dto;

public record DashboardStats(
        long totalUsers,
        long totalDocuments,
        long pendingDocuments,
        long processingDocuments,
        long completedDocuments,
        long failedDocuments
) {}