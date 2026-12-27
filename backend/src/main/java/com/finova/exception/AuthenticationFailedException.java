package com.finova.exception;

/** Wrong credentials or an invalid/expired/reused token (HTTP 401). */
public class AuthenticationFailedException extends RuntimeException {
    public AuthenticationFailedException(String message) {
        super(message);
    }
}
