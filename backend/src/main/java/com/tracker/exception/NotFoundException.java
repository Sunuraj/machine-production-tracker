package com.tracker.exception;

/**
 * Thrown when a requested production entry does not exist (HTTP 404).
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
