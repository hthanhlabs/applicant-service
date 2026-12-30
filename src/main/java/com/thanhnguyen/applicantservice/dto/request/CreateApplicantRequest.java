package com.thanhnguyen.applicantservice.dto.request;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

public record CreateApplicantRequest(
        @NotBlank(message = "Ho ten la bat buoc")
        @Size(max = 200, message = "Ho ten toi da 200 ky tu")
        String fullName,

        @NotNull(message = "Ngay sinh la bat buoc")
        LocalDate dateOfBirth,

        @NotBlank(message = "So CMND/CCCD la bat buoc")
        @Size(max = 20, message = "So CMND/CCCD toi da 20 ky tu")
        String nationalId,

        @NotBlank(message = "Email la bat buoc")
        @Email(message = "Email khong hop le")
        @Size(max = 150, message = "Email toi da 150 ky tu")
        String email,

        @NotBlank(message = "So dien thoai la bat buoc")
        @Size(max = 15, message = "So dien thoai toi da 15 ky tu")
        String phoneNumber,

        @Size(max = 500, message = "Dia chi toi da 500 ky tu")
        String address
) {
}
