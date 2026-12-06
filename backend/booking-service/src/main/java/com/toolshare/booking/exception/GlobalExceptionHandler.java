package com.toolshare.booking.exception;

import com.toolshare.booking.dto.ApiResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String SERVICE_NAME = "booking-service";

    private String correlationId(HttpServletRequest req) {
        String cid = req != null ? req.getHeader("X-Correlation-Id") : null;
        return (cid != null && !cid.isBlank()) ? cid : UUID.randomUUID().toString();
    }

    @ExceptionHandler(ApiException.class)
    @SuppressWarnings("null")
    ResponseEntity<ApiResponse<Void>> handleApiException(ApiException ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> {} ({})", SERVICE_NAME, correlationId(req), req.getRequestURI(), ex.status().value(), ex.getMessage());
        return ResponseEntity.status(ex.status()).body(ApiResponse.error(ex.errorCode(), ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        log.warn("[{}] {} {} -> validation failed: {}", SERVICE_NAME, correlationId(req), req.getRequestURI(), errors.keySet());
        return ResponseEntity.badRequest().body(ApiResponse.validation("Please correct the highlighted fields and try again.", errors));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(v -> {
            String path = v.getPropertyPath().toString();
            String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
            errors.putIfAbsent(field, v.getMessage());
        });
        log.warn("[{}] {} {} -> constraint violation", SERVICE_NAME, correlationId(req), req.getRequestURI());
        return ResponseEntity.badRequest().body(ApiResponse.validation("Please check the entered information and try again.", errors));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> data integrity conflict: {}", SERVICE_NAME, correlationId(req), req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error("DATA_CONFLICT", "This request conflicts with existing information. Please refresh and try again."));
    }

    @ExceptionHandler({EntityNotFoundException.class, NoResourceFoundException.class})
    ResponseEntity<ApiResponse<Void>> handleNotFound(Exception ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> not found: {}", SERVICE_NAME, correlationId(req), req.getRequestURI(), ex.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.error("RESOURCE_NOT_FOUND", "The requested information could not be found."));
    }

    @ExceptionHandler({BadCredentialsException.class, UsernameNotFoundException.class})
    ResponseEntity<ApiResponse<Void>> handleBadCredentials(Exception ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> invalid credentials", SERVICE_NAME, correlationId(req), req.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error("INVALID_CREDENTIALS", "Incorrect email or password. Please try again."));
    }

    @ExceptionHandler({AuthenticationException.class, JwtException.class})
    ResponseEntity<ApiResponse<Void>> handleAuthentication(Exception ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> auth failure: {}", SERVICE_NAME, correlationId(req), req.getRequestURI(), ex.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error("AUTHENTICATION_REQUIRED", "Your session has expired. Please log in again."));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> access denied", SERVICE_NAME, correlationId(req), req.getRequestURI());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error("ACCESS_DENIED", "You don't have permission to perform this action."));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiResponse<Void>> handleUnreadable(Exception ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> malformed request: {}", SERVICE_NAME, correlationId(req), req.getRequestURI(), ex.getClass().getSimpleName());
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("INVALID_REQUEST", "Please check the entered information and try again."));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ApiResponse<Void>> handleMissingParam(MissingServletRequestParameterException ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> missing parameter: {}", SERVICE_NAME, correlationId(req), req.getRequestURI(), ex.getParameterName());
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("MISSING_PARAMETER", "Required information is missing. Please check your input."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> method not allowed: {}", SERVICE_NAME, correlationId(req), req.getRequestURI(), ex.getMethod());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ApiResponse.error("METHOD_NOT_ALLOWED", "This action is not supported."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> upload too large", SERVICE_NAME, correlationId(req), req.getRequestURI());
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(ApiResponse.error("PAYLOAD_TOO_LARGE", "The image is too large. Please upload a smaller image."));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiResponse<Void>> handleUnsupportedMedia(HttpMediaTypeNotSupportedException ex, HttpServletRequest req) {
        log.warn("[{}] {} {} -> unsupported media type", SERVICE_NAME, correlationId(req), req.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ApiResponse.error("UNSUPPORTED_MEDIA_TYPE", "This file format is not supported."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex, HttpServletRequest req) {
        String cid = correlationId(req);
        log.error("[{}] {} {} -> unhandled exception {}", SERVICE_NAME, cid, req.getRequestURI(), ex.getClass().getName(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("INTERNAL_SERVER_ERROR", "Something went wrong on our side. Please try again later."));
    }
}
