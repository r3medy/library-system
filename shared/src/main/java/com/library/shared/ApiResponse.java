package com.library.shared;

import java.util.Map;

import org.springframework.http.HttpStatus;

public record ApiResponse<T>(int statusCode, String message, T data, Object error) {

    public ApiResponse {
        if (message == null) {
            message = "";
        }
        if (error == null) {
            error = Map.of();
        }
    }

    public static <T> ApiResponse<T> ok(int statusCode, T data) {
        return ok(statusCode, defaultMessage(statusCode), data);
    }

    public static ApiResponse<Map<String, Object>> ok(int statusCode, String message) {
        return ok(statusCode, message, Map.of());
    }

    public static <T> ApiResponse<T> ok(int statusCode, String message, T data) {
        return new ApiResponse<>(statusCode, message, data, Map.of());
    }

    public static ApiResponse<Object> fail(int statusCode, String message) {
        return fail(statusCode, message, Map.of());
    }

    public static ApiResponse<Object> fail(int statusCode, String message, Object error) {
        String resolvedMessage = (message == null || message.isBlank())
                ? defaultMessage(statusCode)
                : message;
        return new ApiResponse<>(statusCode, resolvedMessage, Map.of(), error != null ? error : Map.of());
    }

    public static String defaultMessage(int statusCode) {
        if (statusCode == 404) {
            return "Not found";
        }
        HttpStatus resolved = HttpStatus.resolve(statusCode);
        if (resolved != null) {
            return resolved.getReasonPhrase();
        }
        return statusCode >= 400 ? "Error" : "Success";
    }
}
