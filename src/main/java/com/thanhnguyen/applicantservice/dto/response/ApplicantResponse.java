package com.thanhnguyen.applicantservice.dto.response;

import com.thanhnguyen.applicantservice.domain.entity.Applicant;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ApplicantResponse(
        UUID id,
        UUID userId,
        String fullName,
        LocalDate dateOfBirth,
        String nationalId,
        String email,
        String phoneNumber,
        String address,
        Instant createdAt,
        Instant updatedAt
) {
    public static ApplicantResponse from(Applicant applicant) {
        return new ApplicantResponse(
                applicant.getId(),
                applicant.getUserId(),
                applicant.getFullName(),
                applicant.getDateOfBirth(),
                applicant.getNationalId(),
                applicant.getEmail(),
                applicant.getPhoneNumber(),
                applicant.getAddress(),
                applicant.getCreatedAt(),
                applicant.getUpdatedAt()
        );
    }
}
