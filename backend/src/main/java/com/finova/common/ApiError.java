package com.finova.common;

import java.util.List;

/** Error part of the standard API envelope. */
public record ApiError(String code, String message, List<FieldIssue> details) {

    /** One validation problem on one input field. */
    public record FieldIssue(String field, String message) {}

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, List.of());
    }
}
