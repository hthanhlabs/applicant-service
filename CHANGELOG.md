# Changelog

## 2027-01-02

### Cập nhật
- `GlobalExceptionHandler`: tách `MethodArgumentTypeMismatchException` (path variable sai định dạng, ví dụ `{id}` không phải UUID) thành code riêng `APPLICANT_INVALID_PATH_PARAMETER` (400), không còn dùng chung `APPLICANT_VALIDATION_FAILED` với lỗi validate body — message nêu rõ giá trị/tham số/kiểu mong đợi.
- `HttpMessageNotReadableException` (JSON sai cú pháp hoặc field sai kiểu, ví dụ `dateOfBirth` sai format): bóc tách tên field gây lỗi từ `InvalidFormatException`, trả message field-specific (`Invalid value for field: dateOfBirth`) kèm `fieldErrors` thay vì message chung chung `Request body is missing or malformed`.
- Thêm test cho cả 2 thay đổi trên ở `GlobalExceptionHandlerTest`, `ApplicantWebTest`, `ApplicantApiIntegrationTest`.
- `Dockerfile`: thêm `ARG APK_CACHE_BUST` (giá trị `github.sha` truyền từ CI) ngay trước bước `apk update && apk upgrade`, ép layer đó luôn chạy lại — khắc phục việc Docker layer cache (GHA) giữ nguyên bản vá OS package cũ khiến Trivy báo lại CVE đã có bản vá (`sqlite-libs` CVE-2026-154739/154740) dù image được build lại.

## 2026-12-30

### Khởi tạo
- Entity `Applicant`: `userId`, họ tên, ngày sinh, số CMND/CCCD, email, số điện thoại, địa chỉ, `createdAt`, `updatedAt`.
- API: tạo hồ sơ (`POST`), lấy hồ sơ của chính mình (`GET /me`), lấy theo id, cập nhật (`PUT`), danh sách có phân trang (`GET`, chỉ admin).
- Phân quyền qua header `X-User-Id` (UUID) và `X-User-Roles` do gateway gắn sẵn (`RoleHeaderFilter` + `RoleGuard`): owner hoặc `ROLE_ADMIN` được xem/sửa hồ sơ; chỉ `ROLE_ADMIN` được lấy danh sách.
- `userId` luôn lấy từ header `X-User-Id`, bỏ qua `userId` gửi trong body; mỗi `userId` chỉ có một hồ sơ.
- `nationalId` bất biến sau khi tạo (không có trong `UpdateApplicantRequest`, gửi kèm trong body `PUT` sẽ bị bỏ qua).
- Trùng `userId` trả 409 (`APPLICANT_ALREADY_HAS_PROFILE`), trùng `nationalId` trả 409 (`APPLICANT_DUPLICATE_NATIONAL_ID`), kể cả khi tạo đồng thời (bắt `DataIntegrityViolationException` theo tên constraint).
- Format response `ApiResponse`/`ApiErrorResponse` giống `program-service` (`traceId` lấy từ header `X-Correlation-Id`).
- Flyway: 2 bộ migration (Postgres `TIMESTAMPTZ` + H2 test `TIMESTAMP WITH TIME ZONE`), constraint đặt tên `uk_applicants_user_id`, `uk_applicants_national_id`, index `idx_applicants_email`.
- Test: 10 service test trên H2, 2 web test HTTP trên H2, 9 unit test cho `GlobalExceptionHandler`, 22 integration test HTTP trên PostgreSQL thật qua Testcontainers (gồm test tạo đồng thời cùng `userId`), 1 context test.
- Docker: `Dockerfile` multi-stage Java 21 chạy non-root, `docker-compose.yml`; CI giống `program-service` (test, coverage, build image, quét Trivy, pin action theo commit SHA, push `sha-<commit>` + `latest` khi push `main`).

### Cập nhật
- Xử lý `HttpMessageNotReadableException` trong `GlobalExceptionHandler`: JSON sai cú pháp hoặc `dateOfBirth` sai format trả 400 `APPLICANT_VALIDATION_FAILED` (message `Request body is missing or malformed`) thay vì 500.
- Bổ sung test: `GlobalExceptionHandlerTest`, `ApplicantWebTest`; mở rộng `ApplicantApiIntegrationTest` với trùng `userId` tuần tự, `/me` 404, thiếu `X-User-Id` ở `GET`/`PUT`/`/me`, thiếu role ở list, UUID path sai, body `PUT` sai, `PUT` 404, ngày sai format, phân trang/sort, echo `X-Correlation-Id`, kiểm tra trực tiếp ràng buộc unique trên DB.
- CI: thêm `jacocoTestReport` vào lệnh Gradle để artifact `build/reports/jacoco/` có dữ liệu.
- Sửa `.env.example` thành `APPLICANT_DB_PASSWORD=`; `docker-compose.yml` dùng `${DOCKERHUB_USERNAME:-huuthanhmay14th}/applicant-service:${IMAGE_TAG:-latest}` đồng bộ với CI.
- Xác nhận gateway đã có route `/api/applicants/**` → `lb://APPLICANT-SERVICE` trong `config-repo/api-gateway/application.yml`.

## Hạn chế đã biết

| Vấn đề | Ảnh hưởng | Hướng xử lý |
|---|---|---|
| Integration test cần Docker (`@Testcontainers(disabledWithoutDocker = true)`) | Máy không có Docker chỉ chạy test H2 (service, web, handler), bỏ qua 22 integration test trên PostgreSQL | Chạy trên CI hoặc máy có Docker để kiểm chứng thêm luồng PostgreSQL |
| Chưa có CD | Deploy thủ công | Deploy, smoke test, rollback khi có VPS |
| Chưa có cơ chế audit log cho thao tác tạo/sửa hồ sơ (hiện chỉ log khi tạo) | Không biết ai thay đổi dữ liệu khi nào | Ghi log kèm `userId` từ header `X-User-Id`, xem xét bảng audit riêng nếu cần |