package com.thanhnguyen.applicantservice.service;

import com.thanhnguyen.applicantservice.domain.entity.Applicant;
import com.thanhnguyen.applicantservice.dto.request.CreateApplicantRequest;
import com.thanhnguyen.applicantservice.dto.request.UpdateApplicantRequest;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.AccessDeniedException;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.AlreadyHasProfileException;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.ApplicantNotFoundException;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.DuplicateNationalIdException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class ApplicantServiceTest {

    @Autowired
    private ApplicantService applicantService;

    @Test
    void createApplicantSucceeds() {
        UUID userId = UUID.randomUUID();
        String nationalId = uniqueNationalId();

        Applicant created = applicantService.create(userId, sampleCreateRequest(nationalId));

        assertThat(created.getId()).isNotNull();
        assertThat(created.getUserId()).isEqualTo(userId);
        assertThat(created.getNationalId()).isEqualTo(nationalId);
        assertThat(created.getFullName()).isEqualTo("Nguyen Van A");
        assertThat(created.getCreatedAt()).isNotNull();
        assertThat(created.getUpdatedAt()).isNotNull();
    }

    @Test
    void createApplicantWithDuplicateNationalIdThrows() {
        String nationalId = uniqueNationalId();
        applicantService.create(UUID.randomUUID(), sampleCreateRequest(nationalId));

        assertThatThrownBy(() ->
                applicantService.create(UUID.randomUUID(), sampleCreateRequest(nationalId)))
                .isInstanceOf(DuplicateNationalIdException.class);
    }

    @Test
    void createThrowsWhenUserAlreadyHasProfile() {
        UUID userId = UUID.randomUUID();
        applicantService.create(userId, sampleCreateRequest(uniqueNationalId()));

        assertThatThrownBy(() ->
                applicantService.create(userId, sampleCreateRequest(uniqueNationalId())))
                .isInstanceOf(AlreadyHasProfileException.class);
    }

    @Test
    void getByIdThrowsWhenNotFound() {
        assertThatThrownBy(() ->
                applicantService.getById(UUID.randomUUID(), UUID.randomUUID(), false))
                .isInstanceOf(ApplicantNotFoundException.class);
    }

    @Test
    void updateApplicantSucceeds() {
        UUID ownerId = UUID.randomUUID();
        Applicant created = applicantService.create(ownerId, sampleCreateRequest(uniqueNationalId()));

        Applicant updated = applicantService.update(
                created.getId(),
                new UpdateApplicantRequest(
                        "Tran Thi B",
                        LocalDate.of(2003, 1, 15),
                        "updated@example.com",
                        "0987654321",
                        "Ho Chi Minh City"
                ),
                ownerId,
                false
        );

        assertThat(updated.getId()).isEqualTo(created.getId());
        assertThat(updated.getFullName()).isEqualTo("Tran Thi B");
        assertThat(updated.getDateOfBirth()).isEqualTo(LocalDate.of(2003, 1, 15));
        assertThat(updated.getEmail()).isEqualTo("updated@example.com");
        assertThat(updated.getPhoneNumber()).isEqualTo("0987654321");
        assertThat(updated.getAddress()).isEqualTo("Ho Chi Minh City");
    }

    @Test
    void updateDoesNotChangeNationalId() {
        UUID ownerId = UUID.randomUUID();
        String nationalId = uniqueNationalId();
        Applicant created = applicantService.create(ownerId, sampleCreateRequest(nationalId));

        Applicant updated = applicantService.update(
                created.getId(),
                new UpdateApplicantRequest(
                        "Nguyen Van C",
                        LocalDate.of(2002, 3, 10),
                        "c@example.com",
                        "0912345678",
                        "Da Nang"
                ),
                ownerId,
                false
        );

        assertThat(updated.getNationalId()).isEqualTo(nationalId);
    }

    @Test
    void ownerCanUpdateOwnApplicant() {
        UUID ownerId = UUID.randomUUID();
        Applicant created = applicantService.create(ownerId, sampleCreateRequest(uniqueNationalId()));

        Applicant updated = applicantService.update(
                created.getId(),
                new UpdateApplicantRequest(
                        "Owner Updated",
                        LocalDate.of(2004, 6, 1),
                        "owner@example.com",
                        "0901111222",
                        "Ha Noi"
                ),
                ownerId,
                false
        );

        assertThat(updated.getFullName()).isEqualTo("Owner Updated");
    }

    @Test
    void nonAdminCannotUpdateOtherApplicant() {
        UUID ownerId = UUID.randomUUID();
        Applicant created = applicantService.create(ownerId, sampleCreateRequest(uniqueNationalId()));

        assertThatThrownBy(() ->
                applicantService.update(
                        created.getId(),
                        new UpdateApplicantRequest(
                                "Hacker",
                                LocalDate.of(2004, 6, 1),
                                "hacker@example.com",
                                "0901111222",
                                "Unknown"
                        ),
                        UUID.randomUUID(),
                        false
                ))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void adminCanUpdateOtherApplicant() {
        UUID ownerId = UUID.randomUUID();
        Applicant created = applicantService.create(ownerId, sampleCreateRequest(uniqueNationalId()));

        Applicant updated = applicantService.update(
                created.getId(),
                new UpdateApplicantRequest(
                        "Admin Updated",
                        LocalDate.of(2004, 7, 1),
                        "admin@example.com",
                        "0903333444",
                        "Can Tho"
                ),
                UUID.randomUUID(),
                true
        );

        assertThat(updated.getFullName()).isEqualTo("Admin Updated");
    }

    @Test
    void getMeThrowsWhenProfileNotFound() {
        assertThatThrownBy(() -> applicantService.getMe(UUID.randomUUID()))
                .isInstanceOf(ApplicantNotFoundException.class);
    }

    private CreateApplicantRequest sampleCreateRequest(String nationalId) {
        return new CreateApplicantRequest(
                "Nguyen Van A",
                LocalDate.of(2004, 5, 20),
                nationalId,
                "nguyenvana@example.com",
                "0901234567",
                "Ha Noi"
        );
    }

    private String uniqueNationalId() {
        return "NID" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
