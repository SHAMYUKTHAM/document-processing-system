package com.documentprocessor.service.aws;

import com.documentprocessor.dto.ProcessingEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses SQS messages containing either AWS S3 Event Notifications (direct or SNS-wrapped)
 * or internal ProcessingEvent JSON produced by confirm-upload / retries.
 */
@Component
public class S3EventParser {

    public enum PayloadKind {
        S3_EVENTS,
        INTERNAL_EVENT,
        TEST_EVENT,
        INVALID
    }

    public record S3ObjectNotification(String eventName, String bucketName, String s3Key, Long objectSize) {}

    public record ParsedQueuePayload(
            PayloadKind kind,
            List<S3ObjectNotification> s3Events,
            ProcessingEvent internalEvent,
            String errorReason
    ) {}

    private final ObjectMapper objectMapper;

    public S3EventParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ParsedQueuePayload parse(String rawPayload) {
        if (rawPayload == null || rawPayload.isBlank()) {
            return new ParsedQueuePayload(PayloadKind.INVALID, List.of(), null, "Empty SQS payload");
        }

        try {
            JsonNode root = objectMapper.readTree(rawPayload);

            // Unwrap SNS notification envelope if S3 delivered via SNS
            if (root.has("Type") && "Notification".equalsIgnoreCase(root.path("Type").asText())
                    && root.has("Message") && root.path("Message").isTextual()) {
                root = objectMapper.readTree(root.path("Message").asText());
            }

            if (root.has("Event") && "s3:TestEvent".equalsIgnoreCase(root.path("Event").asText())) {
                return new ParsedQueuePayload(PayloadKind.TEST_EVENT, List.of(), null, null);
            }

            if (root.has("Records") && root.path("Records").isArray()) {
                List<S3ObjectNotification> events = new ArrayList<>();
                for (JsonNode record : root.path("Records")) {
                    String eventName = record.path("eventName").asText("");
                    JsonNode s3Node = record.path("s3");
                    String bucket = s3Node.path("bucket").path("name").asText(null);
                    String rawKey = s3Node.path("object").path("key").asText(null);
                    Long size = s3Node.path("object").hasNonNull("size")
                            ? s3Node.path("object").path("size").asLong()
                            : null;

                    if (bucket == null || bucket.isBlank() || rawKey == null || rawKey.isBlank()) {
                        return new ParsedQueuePayload(PayloadKind.INVALID, List.of(), null,
                                "S3 event record missing bucket name or object key");
                    }

                    String decodedKey = decodeS3Key(rawKey);
                    events.add(new S3ObjectNotification(eventName, bucket, decodedKey, size));
                }
                if (events.isEmpty()) {
                    return new ParsedQueuePayload(PayloadKind.INVALID, List.of(), null,
                            "S3 event contained empty Records array");
                }
                return new ParsedQueuePayload(PayloadKind.S3_EVENTS, events, null, null);
            }

            if (root.hasNonNull("documentId")) {
                ProcessingEvent event = objectMapper.treeToValue(root, ProcessingEvent.class);
                return new ParsedQueuePayload(PayloadKind.INTERNAL_EVENT, List.of(), event, null);
            }

            return new ParsedQueuePayload(PayloadKind.INVALID, List.of(), null,
                    "Unrecognized queue message format");
        } catch (Exception e) {
            return new ParsedQueuePayload(PayloadKind.INVALID, List.of(), null,
                    "Malformed queue JSON payload: " + e.getMessage());
        }
    }

    /**
     * Decodes AWS S3 URL-encoded object keys ('+' as space, %XX hex sequences).
     */
    public String decodeS3Key(String rawKey) {
        if (rawKey == null) {
            return null;
        }
        return URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
    }
}
