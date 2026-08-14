package com.virtualaipet.api;

import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiErrorHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);
    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, Object>> handleApi(ApiException exception, HttpServletRequest request) {
        return response(exception.status().value(), exception.code(), exception.getMessage(), request.getRequestURI(),
            retryable(exception.status().value(), exception.code()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException exception,
                                                          HttpServletRequest request) {
        String message = exception.getBindingResult().getFieldErrors().stream()
            .findFirst()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .orElse("请求参数不合法");
        return response(400, "VALIDATION_FAILED", message, request.getRequestURI(), false);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> handleUnreadableBody(HttpMessageNotReadableException exception,
                                                              HttpServletRequest request) {
        return response(400, "VALIDATION_FAILED", "petType: 仅支持 DOG 或 CAT", request.getRequestURI(), false);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<Map<String, Object>> handleMissingResource(NoResourceFoundException exception,
                                                               HttpServletRequest request) {
        return response(404, "NOT_FOUND", "接口不存在", request.getRequestURI(), false);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> handleUnknown(Exception exception, HttpServletRequest request) {
        log.error("Unhandled request failure: {} {}", request.getMethod(), request.getRequestURI(), exception);
        return response(500, "INTERNAL_ERROR", "服务暂时不可用", request.getRequestURI(), true);
    }

    private ResponseEntity<Map<String, Object>> response(int status, String code, String message, String path,
                                                          boolean retryable) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", OffsetDateTime.now());
        body.put("status", status);
        body.put("code", code);
        body.put("message", message);
        body.put("path", path);
        body.put("retryable", retryable);
        return ResponseEntity.status(status).body(body);
    }

    private boolean retryable(int status, String code) {
        if ("CHAT_PROVIDER_UNAVAILABLE".equals(code)
            || "CHAT_SAFETY_SERVICE_UNAVAILABLE".equals(code)
            || "CHAT_REQUEST_IN_PROGRESS".equals(code)
            || "CHAT_RATE_LIMITED".equals(code)) return true;
        return status == 408 || status == 425 || status >= 500;
    }
}
