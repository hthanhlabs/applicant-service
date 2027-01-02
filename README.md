# applicant-service

Service quản lý hồ sơ thí sinh của hệ thống tuyển sinh: tạo, cập nhật, tra cứu hồ sơ ứng viên (không lưu mật khẩu).

Công nghệ: Java 21, Spring Boot 4.2.1 (WebMVC), Spring Data JPA, Flyway, PostgreSQL, Spring Cloud Config, Eureka.

## Vị trí trong hệ thống

```mermaid
flowchart LR
  C[Client] --> N[Nginx] --> G[API Gateway] --> A[applicant-service]
  A --> DB[(PostgreSQL: applicant_db)]
  CS[config-server] -. cấu hình .-> A
  A -. đăng ký .-> E[eureka-server]
```

Port ứng dụng `8082`, port quản trị `9093`. Không port nào được publish ra ngoài Docker network.

Route `/api/applicants/**` trỏ `lb://APPLICANT-SERVICE` đã được cấu hình trong `config-repo/api-gateway/application.yml`, nên có thể gọi qua nginx/api-gateway bằng JWT.

## Phân quyền

`applicant-service` không tự xác thực JWT. Gateway xác thực token và gắn header `X-User-Id` (UUID) và `X-User-Roles` (danh sách role phân tách bởi dấu phẩy); service chỉ đọc các header này để quyết định quyền (`RoleHeaderFilter` + `RoleGuard`). Request không qua gateway phải tự gửi 2 header này.

| Method | Path | Mục đích | Quyền |
|---|---|---|---|
| POST | `/api/applicants` | Tạo hồ sơ | Cần `X-User-Id`; `userId` lấy từ header, bỏ qua body |
| GET | `/api/applicants/me` | Hồ sơ của chính mình | Cần `X-User-Id` (không cần role đặc biệt) |
| GET | `/api/applicants/{id}` | Chi tiết | Owner hoặc `ROLE_ADMIN` |
| PUT | `/api/applicants/{id}` | Cập nhật `fullName`, `dateOfBirth`, `email`, `phoneNumber`, `address` | Owner hoặc `ROLE_ADMIN` |
| GET | `/api/applicants` | Danh sách, phân trang | `ROLE_ADMIN` |

`nationalId` và `userId` không thể sửa sau khi tạo — tránh sai lệch dữ liệu tham chiếu từ các service khác. Không có API xoá hồ sơ. `GET /me` chỉ trả hồ sơ của chính caller (admin chưa có hồ sơ vẫn nhận 404). Với `GET`/`PUT /{id}`, service kiểm tra hồ sơ tồn tại trước rồi mới kiểm tra quyền nên id không tồn tại luôn trả 404.

### Tạo hồ sơ

```json
{
  "fullName": "Nguyen Van A",
  "dateOfBirth": "2004-05-20",
  "nationalId": "001204012345",
  "email": "a@example.com",
  "phoneNumber": "0901234567",
  "address": "Ha Noi"
}
```

Ràng buộc: `fullName` bắt buộc, tối đa 200 ký tự; `dateOfBirth` bắt buộc; `nationalId` bắt buộc, tối đa 20 ký tự, duy nhất; `email` bắt buộc, đúng định dạng, tối đa 150 ký tự; `phoneNumber` bắt buộc, tối đa 15 ký tự; `address` tùy chọn, tối đa 500 ký tự. Mỗi `userId` chỉ được có một hồ sơ.

### Cập nhật hồ sơ

Body `PUT` gồm `fullName`, `dateOfBirth`, `email`, `phoneNumber`, `address` với cùng ràng buộc như trên (trừ `nationalId`). Gửi kèm `nationalId` trong body sẽ bị bỏ qua; `userId` và `nationalId` giữ nguyên.

### Format response

Giống `auth-service`/`program-service`: bọc `ApiResponse`/`ApiErrorResponse` (`success`, `status`, `code`, `message`, `data`, `path`, `traceId`, `timestamp`; lỗi validation có thêm `fieldErrors`). `traceId` được lấy lại từ header `X-Correlation-Id` của request và bị lược bỏ khỏi JSON nếu request không gửi header này.

Code thành công: `APPLICANT_CREATE_SUCCESS` (201), `APPLICANT_FETCH_SUCCESS` (200), `APPLICANT_UPDATE_SUCCESS` (200), `APPLICANT_LIST_SUCCESS` (200).

| HTTP | Code | Khi nào |
|---|---|---|
| 400 | `APPLICANT_VALIDATION_FAILED` | Body vi phạm ràng buộc (`fieldErrors` theo field); JSON sai cú pháp hoặc field sai kiểu (ví dụ `dateOfBirth` sai format) — message nêu rõ tên field, ví dụ `Invalid value for field: dateOfBirth` |
| 400 | `APPLICANT_INVALID_PATH_PARAMETER` | `{id}` trong path không phải UUID hợp lệ — message nêu rõ giá trị, tên tham số và kiểu mong đợi |
| 403 | `APPLICANT_ACCESS_DENIED` | Thiếu/sai `X-User-Id`, không phải owner/admin, hoặc không có `ROLE_ADMIN` khi lấy danh sách |
| 404 | `APPLICANT_NOT_FOUND` | Không tìm thấy hồ sơ (kể cả `/me` chưa có hồ sơ) |
| 409 | `APPLICANT_ALREADY_HAS_PROFILE` | `userId` đã có hồ sơ |
| 409 | `APPLICANT_DUPLICATE_NATIONAL_ID` | Trùng `nationalId` |
| 4xx | `APPLICANT_REQUEST_ERROR` | Lỗi `ResponseStatusException` khác |
| 500 | `APPLICANT_INTERNAL_ERROR` | Lỗi hệ thống, chi tiết chỉ nằm trong log |

`APPLICANT_VALIDATION_FAILED` (lỗi dữ liệu body) và `APPLICANT_INVALID_PATH_PARAMETER` (lỗi định dạng tham số trên path) dùng 2 code riêng biệt dù cùng trả 400, để client phân biệt được nguồn gốc lỗi. Khi gọi qua gateway, lỗi thiếu/sai/revoked token do gateway trả 401 (`GATEWAY_MISSING_TOKEN`, `GATEWAY_INVALID_TOKEN`, `GATEWAY_TOKEN_REVOKED`).

## Database

Migration Postgres nằm ở `src/main/resources/db/migration`; bản H2 cho test nằm ở `src/test/resources/db/migration-h2`.

| Bảng | Nội dung |
|---|---|
| `applicants` | `user_id` (unique), họ tên, ngày sinh, số CMND/CCCD (unique), email, số điện thoại, địa chỉ, `created_at`, `updated_at` |

Unique constraint được đặt tên `uk_applicants_user_id`, `uk_applicants_national_id`; có index `idx_applicants_email`.

## Cấu hình

Cấu hình chính nằm ở `config-repo/applicant-service/application.yml`.

| Biến | Bắt buộc | Mặc định | Ghi chú |
|---|---|---|---|
| `APPLICANT_DB_PASSWORD` | Có | - | Khớp với biến cùng tên bên PostgreSQL |
| `APPLICANT_DB_HOST`, `APPLICANT_DB_PORT`, `APPLICANT_DB_NAME`, `APPLICANT_DB_USERNAME` | Không | `postgres`, `5432`, `applicant_db`, `applicant_user` | |
| `CONFIG_SERVER_URL` | Không | `http://config-server:8888` | Dùng trong `application.yaml` khi profile khác `test` |
| `DOCKERHUB_USERNAME` | Không | `huuthanhmay14th` | Dùng trong tên image của `docker-compose.yml` |
| `IMAGE_TAG` | Không | `latest` | Nên đặt `sha-<commit>` khi deploy |

## Chạy bằng Docker

Cần chạy trước: PostgreSQL (init script `infrastructure/postgres/init/01-init-databases.sh` tạo sẵn `applicant_db`/`applicant_user`), config-server (clone `config-repo` từ GitHub nên cần `CONFIG_GIT_TOKEN` và `applicant-service/application.yml` đã được push lên remote), eureka-server.

```bash
cp .env.example .env
# điền APPLICANT_DB_PASSWORD trong .env (khớp với PostgreSQL)
chmod 600 .env
docker compose pull
docker compose up -d --wait
```

Image lấy theo `${DOCKERHUB_USERNAME:-huuthanhmay14th}/applicant-service:${IMAGE_TAG:-latest}`. Container không publish port ra host; healthcheck gọi `http://localhost:9093/actuator/health`, API gọi trong network `microservices-network` qua port `8082`.

`Dockerfile` có `ARG APK_CACHE_BUST` truyền từ CI (`github.sha`, luôn đổi mỗi build) ngay trước bước `apk update && apk upgrade`, để layer đó luôn chạy lại thay vì bị Docker layer cache (GHA `cache-from`/`cache-to`) giữ nguyên bản vá OS package cũ — tránh Trivy báo lại CVE đã có bản vá trong khi image build lại không thực sự pull bản vá mới. Layer cache của Gradle dependencies phía trên không bị ảnh hưởng.

## Phát triển và test

```bash
./gradlew spotlessApply
./gradlew spotlessCheck test jacocoTestCoverageVerification
```

| Test | Kiểm tra |
|---|---|
| `ApplicantServiceTest` | 10 test trên H2: tạo hồ sơ, trùng `nationalId`, user đã có hồ sơ, không tìm thấy, cập nhật, `nationalId` bất biến, phân quyền owner/admin/non-admin, `/me` chưa có hồ sơ |
| `ApplicantWebTest` | 2 test HTTP trên H2 (không cần Docker): luồng tạo/`/me`/chi tiết/cập nhật/danh sách và các mapping lỗi 400/403/404/409, `X-Correlation-Id` |
| `GlobalExceptionHandlerTest` | 9 unit test: `HttpMessageNotReadableException` → 400, type mismatch → 400, các nhánh `DataIntegrityViolationException` → 409, 403/404/500 |
| `ApplicantApiIntegrationTest` | 22 test HTTP trên PostgreSQL thật qua Testcontainers: luồng API, phân quyền, validation, trùng `userId`/`nationalId`, tạo đồng thời, phân trang/sort, echo correlation id, ràng buộc unique ở DB (cần Docker, không có thì bị bỏ qua) |
| `ApplicantServiceApplicationTests` | Context load |

Coverage tối thiểu 50% số dòng. Report: `build/reports/jacoco/test/html/index.html`.

## CI

Mỗi PR vào `main`: quality check (`spotlessCheck`), test, coverage (`jacocoTestCoverageVerification`), sinh báo cáo coverage (`jacocoTestReport`), build JAR/image, quét Trivy (chặn lỗi CRITICAL/HIGH đã có bản vá). Runner `ubuntu-latest` có Docker nên integration test được chạy thật.

Sau khi merge/push `main`: push image lên Docker Hub với tag `sha-<commit>` và `latest`.

Artifact `build/reports/jacoco/` được upload sau khi chạy `jacocoTestReport`.

## Lịch sử và hạn chế

Xem [CHANGELOG.md](CHANGELOG.md).