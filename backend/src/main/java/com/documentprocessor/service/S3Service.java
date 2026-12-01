package com.documentprocessor.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3PresignerBuilder;

import java.time.Duration;

@Service
public class S3Service {

    private final S3Client s3Client;
    private final String bucketName;

    public S3Service(S3Client s3Client,
                     @Value("${app.aws.s3.bucket}") String bucketName) {
        this.s3Client = s3Client;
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

            s3Client.putBucketPolicy(PutBucketPolicyRequest.builder()
                    .bucket(bucketName)
                    .policy("{\"Version\":\"2012-10-17\",\"Statement\":[{\"Sid\":\"PublicAccessBlock\",\"Effect\":\"Deny\",\"Principal\":\"*\",\"Action\":\"s3:*\",\"Resource\":\"arn:aws:s3:::" + bucketName + "/*\"}]}")
                    .build());
        }
    }

    public String generatePresignedPutUrl(String key, long contentLength) {
        try (S3Presigner presigner = S3Presigner.builder()
                .region(s3Client.serviceEndpoint().region())
                .credentialsProvider(s3Client.credentialsProvider())
                .build()) {

            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentLength(contentLength)
                    .build();

            PresignedPutObjectRequest presignedRequest = presigner.presignedPutObject(
                    PutObjectPresignRequest.builder()
                            .putObjectRequest(putObjectRequest)
                            .signatureDuration(Duration.ofMinutes(15))
                            .build()
            );

            return presignedRequest.url().toString();
        } catch (SdkClientException e) {
            throw new RuntimeException("Failed to generate presigned URL", e);
        }
    }

    public PresignedGetObjectRequest generatePresignedGetUrl(String key) {
        try (S3Presigner presigner = S3Presigner.builder()
                .region(s3Client.serviceEndpoint().region())
                .credentialsProvider(s3Client.credentialsProvider())
                .build()) {

            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();

            return presigner.presignedGetObject(
                    GetObjectPresignRequest.builder()
                            .getObjectRequest(getObjectRequest)
                            .signatureDuration(Duration.ofMinutes(15))
                            .build()
            );
        } catch (SdkClientException e) {
            throw new RuntimeException("Failed to generate presigned download URL", e);
        }
    }

    public void putObject(String key, byte[] content, String contentType) {
        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(contentType)
                .serverSideEncryption(AWS4SSEAlgorithm.AES256)
                .build();

        s3Client.putObject(putObjectRequest, software.amazon.awssdk.core.sync.RequestBody.fromBytes(content));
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
        } catch (NoSuchKeyException e) {
            return false;
        }
    }

    public GetObjectResponse getObjectMetadata(String key) {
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
}