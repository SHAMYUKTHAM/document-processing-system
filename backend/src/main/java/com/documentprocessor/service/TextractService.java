package com.documentprocessor.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.*;

import java.util.ArrayList;
import java.util.List;

@Service
public class TextractService {

    private final TextractClient textractClient;
    private final String region;

    public TextractService(TextractClient textractClient,
                           @Value("${app.aws.region:us-east-1}") String region) {
        this.textractClient = textractClient;
        this.region = region;
    }

    public TextractResult extractTextFromImage(byte[] imageBytes, String mimeType) {
        try {
            DetectDocumentTextRequest request = DetectDocumentTextRequest.builder()
                    .document(Document.builder()
                            .bytes(SdkBytes.fromByteArray(imageBytes))
                            .build())
                    .build();

            DetectDocumentTextResponse response = textractClient.detectDocumentText(request);

            String extractedText = extractBlocksText(response.blocks());
            return new TextractResult(extractedText, false, null);
        } catch (SdkClientException e) {
            throw new RuntimeException("Failed to extract text from image: " + e.getMessage(), e);
        }
    }

    public String startDocumentTextDetectionFromS3(String bucket, String key) {
        try {
            StartDocumentTextDetectionRequest request = StartDocumentTextDetectionRequest.builder()
                    .documentLocation(DocumentLocation.builder()
                            .s3Object(S3Object.builder()
                                    .bucket(bucket)
                                    .name(key)
                                    .build())
                            .build())
                    .build();

            StartDocumentTextDetectionResponse response = textractClient.startDocumentTextDetection(request);
            return response.jobId();
        } catch (SdkClientException e) {
            throw new RuntimeException("Failed to start async document text detection: " + e.getMessage(), e);
        }
    }

    public TextractResult getDocumentTextDetectionResult(String jobId) {
        try {
            GetDocumentTextDetectionRequest request = GetDocumentTextDetectionRequest.builder()
                    .jobId(jobId)
                    .build();

            GetDocumentTextDetectionResponse response = textractClient.getDocumentTextDetection(request);

            List<Block> allBlocks = new ArrayList<>();
            String nextToken = response.nextToken();

            allBlocks.addAll(response.blocks());

            while (nextToken != null) {
                GetDocumentTextDetectionResponse paginationResponse = textractClient.getDocumentTextDetection(
                        GetDocumentTextDetectionRequest.builder()
                                .jobId(jobId)
                                .nextToken(nextToken)
                                .build()
                );
                allBlocks.addAll(paginationResponse.blocks());
                nextToken = paginationResponse.nextToken();
            }

            String extractedText = extractBlocksText(allBlocks);
            return new TextractResult(extractedText, true, jobId);
        } catch (SdkClientException e) {
            throw new RuntimeException("Failed to get async text detection result: " + e.getMessage(), e);
        }
    }

    public JobStatus getJobStatus(String jobId) {
        try {
            GetDocumentTextDetectionRequest request = GetDocumentTextDetectionRequest.builder()
                    .jobId(jobId)
                    .build();

            GetDocumentTextDetectionResponse response = textractClient.getDocumentTextDetection(request);
            return response.jobStatus();
        } catch (SdkClientException e) {
            throw new RuntimeException("Failed to get job status: " + e.getMessage(), e);
        }
    }

    private String extractBlocksText(List<Block> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return "";
        }
        StringBuilder lines = new StringBuilder();
        for (Block block : blocks) {
            if (block.blockType() == BlockType.LINE && block.text() != null && !block.text().isBlank()) {
                if (!lines.isEmpty()) {
                    lines.append('\n');
                }
                lines.append(block.text().trim());
            }
        }
        if (!lines.isEmpty()) {
            return lines.toString();
        }
        StringBuilder words = new StringBuilder();
        for (Block block : blocks) {
            if (block.blockType() == BlockType.WORD && block.text() != null && !block.text().isBlank()) {
                words.append(block.text()).append(' ');
            }
        }
        return words.toString().trim();
    }

    public record TextractResult(String extractedText, boolean isAsync, String jobId) {}

    public record TextractJobStatus(String jobId, JobStatus status, String statusMessage) {}
}