package com.finova.common;

import java.time.Instant;

/**
 * Standard envelope for every API response: {success, data, error, timestamp}.
 * Exactly one of data / error is filled.
 */
public record ApiResponse<T>(boolean success, T data, ApiError error, Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, Instant.now());
    }

    public static <T> ApiResponse<T> failure(ApiError error) {
        return new ApiResponse<>(false, null, error, Instant.now());
    }
}
