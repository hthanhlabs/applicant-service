package com.thanhnguyen.applicantservice.controller;

import com.thanhnguyen.applicantservice.domain.entity.Applicant;
import com.thanhnguyen.applicantservice.dto.request.CreateApplicantRequest;
import com.thanhnguyen.applicantservice.dto.request.UpdateApplicantRequest;
import com.thanhnguyen.applicantservice.dto.response.ApiResponse;
import com.thanhnguyen.applicantservice.dto.response.ApplicantResponse;
import com.thanhnguyen.applicantservice.service.ApplicantService;
import com.thanhnguyen.applicantservice.web.RoleGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/applicants")
@RequiredArgsConstructor
public class ApplicantController {

    private final ApplicantService applicantService;
    private final RoleGuard roleGuard;

    @PostMapping
    public ResponseEntity<ApiResponse<ApplicantResponse>> create(
            @Valid @RequestBody CreateApplicantRequest request,
            HttpServletRequest httpRequest
    ) {
        UUID callerUserId = roleGuard.requireCallerUserId(httpRequest);
        Applicant created = applicantService.create(callerUserId, request);

        ApiResponse<ApplicantResponse> body = ApiResponse.success(
                HttpStatus.CREATED.value(),
                "APPLICANT_CREATE_SUCCESS",
                "Applicant created successfully",
                ApplicantResponse.from(created),
                httpRequest.getRequestURI(),
                httpRequest.getHeader("X-Correlation-Id")
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<ApplicantResponse>> getMe(HttpServletRequest httpRequest) {
        UUID callerUserId = roleGuard.requireCallerUserId(httpRequest);
        Applicant applicant = applicantService.getMe(callerUserId);

        ApiResponse<ApplicantResponse> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "APPLICANT_FETCH_SUCCESS",
                "Applicant fetched successfully",
                ApplicantResponse.from(applicant),
                httpRequest.getRequestURI(),
                httpRequest.getHeader("X-Correlation-Id")
        );

        return ResponseEntity.ok(body);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ApplicantResponse>> getById(
            @PathVariable UUID id,
            HttpServletRequest httpRequest
    ) {
        UUID callerUserId = roleGuard.requireCallerUserId(httpRequest);
        boolean callerIsAdmin = roleGuard.isAdmin(httpRequest);
        Applicant applicant = applicantService.getById(id, callerUserId, callerIsAdmin);

        ApiResponse<ApplicantResponse> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "APPLICANT_FETCH_SUCCESS",
                "Applicant fetched successfully",
                ApplicantResponse.from(applicant),
                httpRequest.getRequestURI(),
                httpRequest.getHeader("X-Correlation-Id")
        );

        return ResponseEntity.ok(body);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ApplicantResponse>> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateApplicantRequest request,
            HttpServletRequest httpRequest
    ) {
        UUID callerUserId = roleGuard.requireCallerUserId(httpRequest);
        boolean callerIsAdmin = roleGuard.isAdmin(httpRequest);
        Applicant updated = applicantService.update(id, request, callerUserId, callerIsAdmin);

        ApiResponse<ApplicantResponse> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "APPLICANT_UPDATE_SUCCESS",
                "Applicant updated successfully",
                ApplicantResponse.from(updated),
                httpRequest.getRequestURI(),
                httpRequest.getHeader("X-Correlation-Id")
        );

        return ResponseEntity.ok(body);
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<ApplicantResponse>>> list(
            Pageable pageable,
            HttpServletRequest httpRequest
    ) {
        roleGuard.requireAdmin(httpRequest);
        Page<ApplicantResponse> page = applicantService.list(pageable)
                .map(ApplicantResponse::from);

        ApiResponse<Page<ApplicantResponse>> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "APPLICANT_LIST_SUCCESS",
                "Applicants fetched successfully",
                page,
                httpRequest.getRequestURI(),
                httpRequest.getHeader("X-Correlation-Id")
        );

        return ResponseEntity.ok(body);
    }
}
