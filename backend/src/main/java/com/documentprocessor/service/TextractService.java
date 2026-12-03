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

            StringBuilder extractedText = new StringBuilder();
            for (Block block : response.blocks()) {
                if (block.blockType() == BlockType.WORD) {
                    extractedText.append(block.text()).append(" ");
                }
            }

            return new TextractResult(extractedText.toString().trim(), false, null);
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

            StringBuilder extractedText = new StringBuilder();
            for (Block block : allBlocks) {
                if (block.blockType() == BlockType.WORD) {
                    extractedText.append(block.text()).append(" ");
                }
            }

            return new TextractResult(extractedText.toString().trim(), true, jobId);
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

    public record TextractResult(String extractedText, boolean isAsync, String jobId) {}

    public record TextractJobStatus(String jobId, JobStatus status, String statusMessage) {}
}