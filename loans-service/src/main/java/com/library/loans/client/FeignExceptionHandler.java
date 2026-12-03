package com.library.loans.client;

import com.library.shared.ApiResponse;
import feign.FeignException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tools.jackson.databind.json.JsonMapper;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FeignExceptionHandler {

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<ApiResponse<Object>> handle(FeignException ex) {
        int status = ex.status() == 404 || ex.status() == 409 ? ex.status() : 503;
        if (status == 503) {
            return ResponseEntity.status(status).body(ApiResponse.fail(status, "Downstream service unavailable"));
        }
        ApiResponse<?> downstream = parseDownstream(ex);
        if (downstream != null) {
            return ResponseEntity.status(status)
                    .body(ApiResponse.fail(status, downstream.message(), downstream.error()));
        }
        String fallback = status == 404 ? "Not found" : "Conflict";
        return ResponseEntity.status(status).body(ApiResponse.fail(status, fallback));
    }

    private ApiResponse<?> parseDownstream(FeignException ex) {
        String body = ex.contentUTF8();
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return JsonMapper.shared().readValue(body, ApiResponse.class);
        } catch (Exception ignored) {
            return null;
        }
    }
}
