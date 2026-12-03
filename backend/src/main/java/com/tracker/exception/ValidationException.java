package com.tracker.exception;

import java.util.Collections;
import java.util.List;

/**
 * Thrown when input validation or business rules fail (HTTP 400).
 */
public class ValidationException extends RuntimeException {

    private final List<String> details;

    public ValidationException(String message) {
        super(message);
        this.details = List.of(message);
    }

    public ValidationException(String message, List<String> details) {
        super(message);
        this.details = details == null ? Collections.emptyList() : List.copyOf(details);
    }

    public List<String> getDetails() {
        return details;
    }
}
