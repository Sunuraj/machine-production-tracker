package com.tracker.exception;

/**
 * Thrown when a machine/date/hour slot is already occupied (HTTP 409).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
