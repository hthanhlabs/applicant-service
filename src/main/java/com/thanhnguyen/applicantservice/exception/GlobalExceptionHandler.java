package com.thanhnguyen.applicantservice.exception;

import com.thanhnguyen.applicantservice.dto.response.ApiErrorResponse;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.exc.InvalidFormatException;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String UK_APPLICANTS_USER_ID = "uk_applicants_user_id";
    private static final String UK_APPLICANTS_NATIONAL_ID = "uk_applicants_national_id";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        return buildError(HttpStatus.BAD_REQUEST, "APPLICANT_VALIDATION_FAILED",
                "Request validation failed", request, errors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleNotReadable(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        String message = "Request body is missing or malformed";
        Map<String, String> fieldErrors = null;

        Throwable cause = ex.getCause();
        if (cause instanceof InvalidFormatException ife && !ife.getPath().isEmpty()) {
            String fieldName = ife.getPath().get(0).getPropertyName();
            String targetType = ife.getTargetType() != null
                    ? ife.getTargetType().getSimpleName()
                    : "expected type";
            message = "Invalid value for field: " + fieldName;
            fieldErrors = Map.of(fieldName, "Invalid format, expected: " + targetType);
        }

        return buildError(HttpStatus.BAD_REQUEST, "APPLICANT_VALIDATION_FAILED",
                message, request, fieldErrors);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String requiredType = ex.getRequiredType() != null
                ? ex.getRequiredType().getSimpleName()
                : "valid format";
        String message = String.format(
                "Invalid value '%s' for parameter '%s': expected %s",
                ex.getValue(), ex.getName(), requiredType);
        return buildError(HttpStatus.BAD_REQUEST, "APPLICANT_INVALID_PATH_PARAMETER",
                message, request, null);
    }

    @ExceptionHandler(ApplicantNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            ApplicantNotFoundException ex, HttpServletRequest request) {
        return buildError(HttpStatus.NOT_FOUND, "APPLICANT_NOT_FOUND", ex.getMessage(), request, null);
    }

    @ExceptionHandler(DuplicateNationalIdException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicate(
            DuplicateNationalIdException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, "APPLICANT_DUPLICATE_NATIONAL_ID",
                ex.getMessage(), request, null);
    }

    @ExceptionHandler(AlreadyHasProfileException.class)
    public ResponseEntity<ApiErrorResponse> handleAlreadyHasProfile(
            AlreadyHasProfileException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, "APPLICANT_ALREADY_HAS_PROFILE", ex.getMessage(), request, null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(
            DataIntegrityViolationException ex, HttpServletRequest request) {
        String rootMessage = ex.getMostSpecificCause().getMessage();
        String normalized = rootMessage == null ? "" : rootMessage.toLowerCase(Locale.ROOT);
        if (normalized.contains(UK_APPLICANTS_USER_ID) || normalized.contains("user_id")) {
            return buildError(HttpStatus.CONFLICT, "APPLICANT_ALREADY_HAS_PROFILE",
                    "Nguoi dung da co ho so ung vien", request, null);
        }
        if (normalized.contains(UK_APPLICANTS_NATIONAL_ID) || normalized.contains("national_id")) {
            return buildError(HttpStatus.CONFLICT, "APPLICANT_DUPLICATE_NATIONAL_ID",
                    "So CMND/CCCD da ton tai", request, null);
        }
        log.warn("Unrecognized unique constraint violation path={} rootMessage={}",
                request.getRequestURI(), rootMessage);
        return buildError(HttpStatus.CONFLICT, "APPLICANT_DUPLICATE_NATIONAL_ID",
                "So CMND/CCCD da ton tai", request, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {
        return buildError(HttpStatus.FORBIDDEN, "APPLICANT_ACCESS_DENIED", ex.getMessage(), request, null);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleStatus(
            ResponseStatusException ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        return buildError(status, "APPLICANT_REQUEST_ERROR", status.getReasonPhrase(), request, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleGeneric(Exception ex, HttpServletRequest request) {
        log.error("Unhandled error path={}", request.getRequestURI(), ex);
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "APPLICANT_INTERNAL_ERROR",
                "Unexpected internal error", request, null);
    }

    private ResponseEntity<ApiErrorResponse> buildError(
            HttpStatus status, String code, String message, HttpServletRequest request,
            Map<String, String> fieldErrors) {
        if (status.is4xxClientError()) {
            log.warn("Request rejected status={} code={} path={}", status.value(), code, request.getRequestURI());
        }
        ApiErrorResponse body = ApiErrorResponse.of(
                status.value(), code, message, request.getRequestURI(),
                request.getHeader("X-Correlation-Id"), fieldErrors);
        return ResponseEntity.status(status).body(body);
    }
}
