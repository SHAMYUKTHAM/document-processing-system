package com.documentprocessor.dto;

public record UploadUrlResponse(
        String uploadUrl,
        String documentId,
        String s3Key
) {}