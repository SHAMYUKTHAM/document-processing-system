package com.documentprocessor.dto;

import com.documentprocessor.entity.DocumentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UploadUrlRequest(
        @NotBlank(message = "File name is required")
        @Size(max = 255, message = "File name cannot exceed 255 characters")
        String fileName,

        @NotBlank(message = "File type is required")
        @Size(max = 100, message = "File type cannot exceed 100 characters")
        String fileType,

        @NotNull(message = "File size is required")
        @Positive(message = "File size must be positive")
        Long fileSize,

        DocumentType documentType
) {
    public UploadUrlRequest(String fileName, String fileType, long fileSize) {
        this(fileName, fileType, Long.valueOf(fileSize), DocumentType.AUTO);
    }
}
