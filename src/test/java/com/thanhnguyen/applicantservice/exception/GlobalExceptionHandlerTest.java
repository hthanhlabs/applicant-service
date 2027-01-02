package com.thanhnguyen.applicantservice.exception;

import com.thanhnguyen.applicantservice.dto.response.ApiErrorResponse;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.AccessDeniedException;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.ApplicantNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.exc.InvalidFormatException;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleNotReadableReturns400ValidationFailed() {
        HttpMessageNotReadableException ex =
                new HttpMessageNotReadableException("Cannot deserialize value", emptyInputMessage());

        ResponseEntity<ApiErrorResponse> response =
                handler.handleNotReadable(ex, request("/api/applicants", "corr-1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_VALIDATION_FAILED");
        assertThat(response.getBody().message()).isEqualTo("Request body is missing or malformed");
        assertThat(response.getBody().path()).isEqualTo("/api/applicants");
        assertThat(response.getBody().traceId()).isEqualTo("corr-1");
        assertThat(response.getBody().fieldErrors()).isNull();
    }

    @Test
    void handleNotReadableWithInvalidFormatReturnsFieldSpecificMessage() {
        InvalidFormatException cause = InvalidFormatException.from(
                null, "Cannot deserialize value of type LocalDate", "not-a-date", LocalDate.class);
        cause.prependPath(new Object(), "dateOfBirth");
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "Cannot deserialize value", cause, emptyInputMessage());

        ResponseEntity<ApiErrorResponse> response =
                handler.handleNotReadable(ex, request("/api/applicants", "corr-2"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_VALIDATION_FAILED");
        assertThat(response.getBody().message()).isEqualTo("Invalid value for field: dateOfBirth");
        assertThat(response.getBody().fieldErrors())
                .containsEntry("dateOfBirth", "Invalid format, expected: LocalDate");
    }

    @Test
    void handleTypeMismatchReturns400WithInvalidPathParameterCode() {
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "adad-dadd", UUID.class, "id", null, new IllegalArgumentException("bad uuid"));

        ResponseEntity<ApiErrorResponse> response =
                handler.handleTypeMismatch(ex, request("/api/applicants/adad-dadd", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_INVALID_PATH_PARAMETER");
        assertThat(response.getBody().message())
                .isEqualTo("Invalid value 'adad-dadd' for parameter 'id': expected UUID");
        assertThat(response.getBody().fieldErrors()).isNull();
    }

    @Test
    void handleDataIntegrityUserIdConstraintMapsToAlreadyHasProfile() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException(
                "insert failed",
                new RuntimeException(
                        "duplicate key value violates unique constraint \"uk_applicants_user_id\""));

        ResponseEntity<ApiErrorResponse> response =
                handler.handleDataIntegrity(ex, request("/api/applicants", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_ALREADY_HAS_PROFILE");
    }

    @Test
    void handleDataIntegrityNationalIdConstraintMapsToDuplicateNationalId() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException(
                "insert failed",
                new RuntimeException(
                        "duplicate key value violates unique constraint \"uk_applicants_national_id\""));

        ResponseEntity<ApiErrorResponse> response =
                handler.handleDataIntegrity(ex, request("/api/applicants", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_DUPLICATE_NATIONAL_ID");
    }

    @Test
    void handleDataIntegrityUnrecognizedConstraintDefaultsToDuplicateNationalId() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException(
                "insert failed",
                new RuntimeException("some other integrity violation"));

        ResponseEntity<ApiErrorResponse> response =
                handler.handleDataIntegrity(ex, request("/api/applicants", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_DUPLICATE_NATIONAL_ID");
    }

    @Test
    void handleDataIntegrityWithNullRootMessageDefaultsToDuplicateNationalId() {
        DataIntegrityViolationException ex =
                new DataIntegrityViolationException("insert failed", new RuntimeException());

        ResponseEntity<ApiErrorResponse> response =
                handler.handleDataIntegrity(ex, request("/api/applicants", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_DUPLICATE_NATIONAL_ID");
    }

    @Test
    void handleAccessDeniedReturns403() {
        ResponseEntity<ApiErrorResponse> response = handler.handleAccessDenied(
                new AccessDeniedException("Ban khong co quyen truy cap ho so ung vien nay"),
                request("/api/applicants/1", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_ACCESS_DENIED");
        assertThat(response.getBody().message())
                .isEqualTo("Ban khong co quyen truy cap ho so ung vien nay");
    }

    @Test
    void handleNotFoundReturns404() {
        ResponseEntity<ApiErrorResponse> response = handler.handleNotFound(
                new ApplicantNotFoundException("Khong tim thay ho so ung vien: 1"),
                request("/api/applicants/1", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_NOT_FOUND");
        assertThat(response.getBody().traceId()).isNull();
    }

    @Test
    void handleGenericReturns500WithoutInternalDetails() {
        ResponseEntity<ApiErrorResponse> response =
                handler.handleGeneric(new RuntimeException("database password leaked"),
                        request("/api/applicants", "corr-500"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(500);
        assertThat(response.getBody().code()).isEqualTo("APPLICANT_INTERNAL_ERROR");
        assertThat(response.getBody().message()).isEqualTo("Unexpected internal error");
        assertThat(response.getBody().message()).doesNotContain("password");
        assertThat(response.getBody().traceId()).isEqualTo("corr-500");
    }

    private HttpInputMessage emptyInputMessage() {
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return InputStream.nullInputStream();
            }

            @Override
            public HttpHeaders getHeaders() {
                return new HttpHeaders();
            }
        };
    }

    private MockHttpServletRequest request(String uri, String correlationId) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        if (correlationId != null) {
            request.addHeader("X-Correlation-Id", correlationId);
        }
        return request;
    }
}
