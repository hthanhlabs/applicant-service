package com.thanhnguyen.applicantservice.service;

import com.thanhnguyen.applicantservice.domain.entity.Applicant;
import com.thanhnguyen.applicantservice.dto.request.CreateApplicantRequest;
import com.thanhnguyen.applicantservice.dto.request.UpdateApplicantRequest;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.AccessDeniedException;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.AlreadyHasProfileException;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.ApplicantNotFoundException;
import com.thanhnguyen.applicantservice.exception.ApplicantExceptions.DuplicateNationalIdException;
import com.thanhnguyen.applicantservice.repository.ApplicantRepository;
import com.thanhnguyen.applicantservice.web.RoleGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApplicantService {

    private final ApplicantRepository applicantRepository;
    private final RoleGuard roleGuard;

    @Transactional
    public Applicant create(UUID callerUserId, CreateApplicantRequest request) {
        if (callerUserId == null) {
            throw new AccessDeniedException("Khong xac dinh duoc nguoi dung goi");
        }
        if (applicantRepository.existsByUserId(callerUserId)) {
            throw new AlreadyHasProfileException("Nguoi dung da co ho so ung vien: " + callerUserId);
        }
        if (applicantRepository.existsByNationalId(request.nationalId())) {
            throw new DuplicateNationalIdException("So CMND/CCCD da ton tai: " + request.nationalId());
        }

        Applicant applicant = Applicant.builder()
                .userId(callerUserId)
                .fullName(request.fullName())
                .dateOfBirth(request.dateOfBirth())
                .nationalId(request.nationalId())
                .email(request.email())
                .phoneNumber(request.phoneNumber())
                .address(request.address())
                .build();

        Applicant saved = applicantRepository.save(applicant);
        log.info("Applicant created id={} userId={}", saved.getId(), saved.getUserId());
        return saved;
    }

    public Applicant getById(UUID id, UUID callerUserId, boolean callerIsAdmin) {
        Applicant applicant = findByIdOrThrow(id);
        roleGuard.requireSelfOrAdmin(callerUserId, callerIsAdmin, applicant.getUserId());
        return applicant;
    }

    public Applicant getMe(UUID callerUserId) {
        if (callerUserId == null) {
            throw new AccessDeniedException("Khong xac dinh duoc nguoi dung goi");
        }
        return applicantRepository.findByUserId(callerUserId)
                .orElseThrow(() -> new ApplicantNotFoundException(
                        "Khong tim thay ho so ung vien cua nguoi dung: " + callerUserId));
    }

    public Page<Applicant> list(Pageable pageable) {
        return applicantRepository.findAll(pageable);
    }

    @Transactional
    public Applicant update(
            UUID id,
            UpdateApplicantRequest request,
            UUID callerUserId,
            boolean callerIsAdmin
    ) {
        Applicant applicant = findByIdOrThrow(id);
        roleGuard.requireSelfOrAdmin(callerUserId, callerIsAdmin, applicant.getUserId());

        applicant.setFullName(request.fullName());
        applicant.setDateOfBirth(request.dateOfBirth());
        applicant.setEmail(request.email());
        applicant.setPhoneNumber(request.phoneNumber());
        applicant.setAddress(request.address());
        return applicantRepository.save(applicant);
    }

    private Applicant findByIdOrThrow(UUID id) {
        return applicantRepository.findById(id)
                .orElseThrow(() -> new ApplicantNotFoundException("Khong tim thay ho so ung vien: " + id));
    }
}
