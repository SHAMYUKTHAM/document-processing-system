package com.documentprocessor;

import com.documentprocessor.service.aws.S3EventParser;
import com.documentprocessor.service.aws.S3EventParser.ParsedQueuePayload;
import com.documentprocessor.service.aws.S3EventParser.PayloadKind;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class S3EventParserTest {

    private final S3EventParser parser = new S3EventParser(new ObjectMapper());

    @Test
    void parsesStandardS3ObjectCreatedWithUrlEncodedPlusAndSpaces() {
        String s3Json = """
                {
                  "Records": [
                    {
                      "eventSource": "aws:s3",
                      "eventName": "ObjectCreated:Put",
                      "s3": {
                        "bucket": { "name": "docflow-prod-bucket" },
                        "object": {
                          "key": "documents/DOC123456_ABCD/invoice+sample%20%281%29.pdf",
                          "size": 245760,
                          "eTag": "abc123etag"
                        }
                      }
                    }
                  ]
                }
                """;

        ParsedQueuePayload parsed = parser.parse(s3Json);
        assertEquals(PayloadKind.S3_EVENTS, parsed.kind());
        assertEquals(1, parsed.s3Events().size());
        var event = parsed.s3Events().get(0);
        assertEquals("docflow-prod-bucket", event.bucketName());
        assertEquals("documents/DOC123456_ABCD/invoice sample (1).pdf", event.s3Key());
        assertEquals(245760L, event.objectSize());
        assertTrue(event.eventName().startsWith("ObjectCreated:"));
    }

    @Test
    void parsesSnsWrappedS3EventNotification() throws Exception {
        String inner = """
                {"Records":[{"eventSource":"aws:s3","eventName":"ObjectCreated:CompleteMultipartUpload","s3":{"bucket":{"name":"docflow-prod"},"object":{"key":"documents/DOC9/marksheet+2026.png","size":1024}}}]}
                """;
        String wrapped = """
                {
                  "Type": "Notification",
                  "Message": %s
                }
                """.formatted(new ObjectMapper().writeValueAsString(inner));

        ParsedQueuePayload parsed = parser.parse(wrapped);
        assertEquals(PayloadKind.S3_EVENTS, parsed.kind());
        assertEquals(1, parsed.s3Events().size());
        assertEquals("documents/DOC9/marksheet 2026.png", parsed.s3Events().get(0).s3Key());
    }

    @Test
    void recognizesS3TestEventSafely() {
        String testEvent = """
                {
                  "Service": "Amazon S3",
                  "Event": "s3:TestEvent",
                  "Bucket": "docflow-prod-bucket"
                }
                """;

        ParsedQueuePayload parsed = parser.parse(testEvent);
        assertEquals(PayloadKind.TEST_EVENT, parsed.kind());
    }

    @Test
    void parsesInternalProcessingEventFallback() {
        String internalJson = """
                {
                  "documentId": "DOC0001_TEST",
                  "bucketName": "test-bucket",
                  "s3Key": "documents/DOC0001_TEST/doc.pdf",
                  "fileType": "application/pdf"
                }
                """;

        ParsedQueuePayload parsed = parser.parse(internalJson);
        assertEquals(PayloadKind.INTERNAL_EVENT, parsed.kind());
        assertNotNull(parsed.internalEvent());
        assertEquals("DOC0001_TEST", parsed.internalEvent().documentId());
    }

    @Test
    void rejectsMalformedOrEmptyPayloadWithoutThrowing() {
        assertEquals(PayloadKind.INVALID, parser.parse("").kind());
        assertEquals(PayloadKind.INVALID, parser.parse("{not-json").kind());
        assertEquals(PayloadKind.INVALID, parser.parse("{}").kind());
    }
}
