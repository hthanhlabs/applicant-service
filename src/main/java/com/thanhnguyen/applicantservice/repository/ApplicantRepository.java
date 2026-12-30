package com.thanhnguyen.applicantservice.repository;

import com.thanhnguyen.applicantservice.domain.entity.Applicant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ApplicantRepository extends JpaRepository<Applicant, UUID> {

    boolean existsByNationalId(String nationalId);

    boolean existsByUserId(UUID userId);

    Optional<Applicant> findByUserId(UUID userId);
}
