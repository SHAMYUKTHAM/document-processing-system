package com.documentprocessor.exception;

/**
 * Signals a transient AWS or I/O failure during queue message consumption so SQS
 * retains the message for redelivery and dead-letter queue handling.
 */
public class TransientProcessingException extends RuntimeException {

    public TransientProcessingException(String message, Throwable cause) {
        super(message, cause);
    }

    public TransientProcessingException(String message) {
        super(message);
    }
}
