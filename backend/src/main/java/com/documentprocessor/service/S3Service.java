package com.documentprocessor.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.nio.ByteBuffer;
import java.time.Duration;

@Service
public class S3Service {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final String bucketName;

    @Value("${app.aws.s3.presign-expiration-minutes:15}")
    private long presignExpirationMinutes = 15L;

    public S3Service(S3Client s3Client,
                     S3Presigner s3Presigner,
                     @Value("${app.aws.s3.bucket}") String bucketName) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.bucketName = bucketName;
    }

    public boolean bucketExists() {
        try {
            HeadBucketRequest headBucketRequest = HeadBucketRequest.builder()
                    .bucket(bucketName)
                    .build();
            s3Client.headBucket(headBucketRequest);
            return true;
        } catch (NoSuchBucketException e) {
            return false;
        }
    }

    public void createBucketIfNotExists() {
        if (!bucketExists()) {
            CreateBucketRequest createBucketRequest = CreateBucketRequest.builder()
                    .bucket(bucketName)
                    .build();
            s3Client.createBucket(createBucketRequest);

            s3Client.putPublicAccessBlock(PutPublicAccessBlockRequest.builder()
                    .bucket(bucketName)
                    .publicAccessBlockConfiguration(PublicAccessBlockConfiguration.builder()
                            .blockPublicAcls(true)
                            .ignorePublicAcls(true)
                            .blockPublicPolicy(true)
                            .restrictPublicBuckets(true)
                            .build())
                    .build());
        }
    }

    public String generatePresignedPutUrl(String key, long contentLength) {
        return generatePresignedPutUrl(key, null, contentLength);
    }

    public String generatePresignedPutUrl(String key, String contentType, long contentLength) {
        try {
            PutObjectRequest.Builder putBuilder = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentLength(contentLength);

            if (contentType != null && !contentType.isBlank()) {
                putBuilder.contentType(contentType);
            }

            PresignedPutObjectRequest presignedRequest = s3Presigner.presignPutObject(
                    PutObjectPresignRequest.builder()
                            .putObjectRequest(putBuilder.build())
                            .signatureDuration(Duration.ofMinutes(Math.max(1L, presignExpirationMinutes)))
                            .build()
            );

            return presignedRequest.url().toString();
        } catch (SdkClientException e) {
            throw new RuntimeException("Failed to generate presigned URL", e);
        }
    }

    public PresignedGetObjectRequest generatePresignedGetUrl(String key) {
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();

            return s3Presigner.presignGetObject(
                    GetObjectPresignRequest.builder()
                            .getObjectRequest(getObjectRequest)
                            .signatureDuration(Duration.ofMinutes(Math.max(1L, presignExpirationMinutes)))
                            .build()
            );
        } catch (SdkClientException e) {
            throw new RuntimeException("Failed to generate presigned download URL", e);
        }
    }

    public String generatePresignedDownloadUrl(String key) {
        return generatePresignedGetUrl(key).url().toString();
    }

    public void putObject(String key, byte[] content, String contentType) {
        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(contentType)
                .serverSideEncryption(ServerSideEncryption.AES256)
                .build();

        s3Client.putObject(putObjectRequest, RequestBody.fromBytes(content));
    }

    public void deleteObject(String key) {
        DeleteObjectRequest deleteObjectRequest = DeleteObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();

        s3Client.deleteObject(deleteObjectRequest);
    }

    public boolean objectExists(String key) {
        try {
            HeadObjectRequest headObjectRequest = HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();
            s3Client.headObject(headObjectRequest);
            return true;
        } catch (NoSuchKeyException | NoSuchBucketException e) {
            return false;
        }
    }

    public HeadObjectResponse getObjectMetadata(String key) {
        HeadObjectRequest headObjectRequest = HeadObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();
        return s3Client.headObject(headObjectRequest);
    }

    public String getBucketName() {
        return bucketName;
    }

    public S3Client s3Client() {
        return s3Client;
    }

    public ByteBuffer getObjectContent(String key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();

        ResponseBytes<GetObjectResponse> responseBytes = s3Client.getObjectAsBytes(request);
        return responseBytes.asByteBuffer();
    }

    public byte[] getObjectBytes(String key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();

        ResponseBytes<GetObjectResponse> responseBytes = s3Client.getObjectAsBytes(request);
        return responseBytes.asByteArray();
    }

    /**
     * Reads only the first maxBytes of an S3 object using a Range request
     * so file magic signatures can be verified without buffering large PDFs.
     */
    public byte[] readObjectPrefix(String key, int maxBytes) {
        int safeLen = Math.max(4, Math.min(maxBytes, 64));
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .range("bytes=0-" + (safeLen - 1))
                .build();
        ResponseBytes<GetObjectResponse> responseBytes = s3Client.getObjectAsBytes(request);
        return responseBytes.asByteArray();
    }

    public boolean verifyFileSignature(String contentType, byte[] headerBytes) {
        if (contentType == null || headerBytes == null || headerBytes.length < 3) {
            return false;
        }
        String lower = contentType.trim().toLowerCase();
        if (lower.contains("pdf")) {
            return headerBytes.length >= 5
                    && headerBytes[0] == '%'
                    && headerBytes[1] == 'P'
                    && headerBytes[2] == 'D'
                    && headerBytes[3] == 'F'
                    && headerBytes[4] == '-';
        }
        if (lower.equals("image/png")) {
            return headerBytes.length >= 4
                    && (headerBytes[0] & 0xFF) == 0x89
                    && headerBytes[1] == 'P'
                    && headerBytes[2] == 'N'
                    && headerBytes[3] == 'G';
        }
        if (lower.equals("image/jpeg") || lower.equals("image/jpg")) {
            return (headerBytes[0] & 0xFF) == 0xFF
                    && (headerBytes[1] & 0xFF) == 0xD8
                    && (headerBytes[2] & 0xFF) == 0xFF;
        }
        return false;
    }
}
