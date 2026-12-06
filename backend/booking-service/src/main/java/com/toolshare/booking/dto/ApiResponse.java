package com.toolshare.booking.dto;

import java.time.Instant;
import java.util.Map;

public record ApiResponse<T>(
        boolean success,
        String message,
        String errorCode,
        T data,
        Map<String, String> fieldErrors,
        Map<String, String> errors,
        Instant timestamp
) {
    public ApiResponse(boolean success, String message, T data, Map<String, String> errors) {
        this(success, message, null, data, errors, errors, Instant.now());
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, null, data, null, null, Instant.now());
    }

    public static ApiResponse<Void> ok(String message) {
        return new ApiResponse<>(true, message, null, null, null, null, Instant.now());
    }

    public static ApiResponse<Void> error(String message) {
        return new ApiResponse<>(false, message, "BUSINESS_ERROR", null, null, null, Instant.now());
    }

    public static ApiResponse<Void> error(String errorCode, String message) {
        return new ApiResponse<>(false, message, errorCode, null, null, null, Instant.now());
    }

    public static ApiResponse<Void> validation(String message, Map<String, String> fieldErrors) {
        return new ApiResponse<>(false, message, "VALIDATION_ERROR", null, fieldErrors, fieldErrors, Instant.now());
    }
}
