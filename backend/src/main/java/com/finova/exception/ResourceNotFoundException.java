package com.finova.exception;

/** The requested record does not exist or does not belong to the current user (HTTP 404). */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
