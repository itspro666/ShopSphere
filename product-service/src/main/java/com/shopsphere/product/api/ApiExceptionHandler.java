package com.shopsphere.product.api;

import com.shopsphere.common.api.ApiError;
import com.shopsphere.product.service.AdminOperationConflictException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException exception, HttpServletRequest request) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .orElse("Validation failed");
        return ResponseEntity.badRequest().body(
                new ApiError(Instant.now(), 400, "Validation Failed", message, request.getRequestURI()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<ApiError> notFound(NoSuchElementException exception, HttpServletRequest request) {
        return ResponseEntity.status(404).body(
                new ApiError(Instant.now(), 404, "Not Found", exception.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(AdminOperationConflictException.class)
    ResponseEntity<ApiError> conflict(AdminOperationConflictException exception, HttpServletRequest request) {
        return ResponseEntity.status(409).body(
                new ApiError(Instant.now(), 409, "Conflict", exception.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> badRequest(IllegalArgumentException exception, HttpServletRequest request) {
        return ResponseEntity.badRequest().body(
                new ApiError(Instant.now(), 400, "Bad Request", exception.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> failed(Exception exception, HttpServletRequest request) {
        return ResponseEntity.status(500).body(
                new ApiError(Instant.now(), 500, "Internal Server Error",
                        "The request could not be completed", request.getRequestURI()));
    }
}
