package com.finova.exception;

/** Correct credentials, but the account may not log in (deactivated / not verified) (HTTP 403). */
public class AccountDisabledException extends RuntimeException {
    private final String code;

    public AccountDisabledException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
