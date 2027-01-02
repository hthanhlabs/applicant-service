package com.thanhnguyen.applicantservice;

import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
        "spring.flyway.locations=classpath:db/migration"
})
@AutoConfigureRestTestClient
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class ApplicantApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private RestTestClient client;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createApplicantReturns201AndUsesHeaderUserId() {
        UUID callerId = UUID.randomUUID();
        UUID fakeBodyUserId = UUID.randomUUID();
        String nationalId = uniqueNationalId();

        Map<String, Object> payload = createPayload(nationalId, "Nguyen Van A");
        payload = new java.util.HashMap<>(payload);
        payload.put("userId", fakeBodyUserId.toString());

        client.post().uri("/api/applicants")
                .header("X-User-Id", callerId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(payload)
                .exchange()
                .expectStatus().isEqualTo(201)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("success").asBoolean()).isTrue();
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_CREATE_SUCCESS");
                    assertThat(body.path("data").path("userId").asText()).isEqualTo(callerId.toString());
                    assertThat(body.path("data").path("nationalId").asText()).isEqualTo(nationalId);
                });
    }

    @Test
    void getMeReturnsOwnProfile() {
        UUID callerId = UUID.randomUUID();
        String applicantId = createApplicant(callerId, uniqueNationalId());

        client.get().uri("/api/applicants/me")
                .header("X-User-Id", callerId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("data").path("id").asText()).isEqualTo(applicantId));
    }

    @Test
    void getByIdAllowsOwnerAndAdminButDeniesOtherUser() {
        UUID ownerId = UUID.randomUUID();
        String applicantId = createApplicant(ownerId, uniqueNationalId());

        client.get().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", ownerId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(200);

        client.get().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(403)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText()).isEqualTo("APPLICANT_ACCESS_DENIED"));

        client.get().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER,ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(200);
    }

    @Test
    void updateByOwnerSucceedsAndKeepsNationalId() {
        UUID ownerId = UUID.randomUUID();
        String nationalId = uniqueNationalId();
        String applicantId = createApplicant(ownerId, nationalId);

        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("fullName", "Owner Updated");
        payload.put("dateOfBirth", "2003-01-15");
        payload.put("nationalId", uniqueNationalId());
        payload.put("email", "owner.updated@example.com");
        payload.put("phoneNumber", "0987654321");
        payload.put("address", "Ho Chi Minh City");

        client.put().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", ownerId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(payload)
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("data").path("fullName").asText()).isEqualTo("Owner Updated");
                    assertThat(body.path("data").path("nationalId").asText()).isEqualTo(nationalId);
                });
    }

    @Test
    void updateByOtherNonAdminReturns403WhileAdminSucceeds() {
        UUID ownerId = UUID.randomUUID();
        String applicantId = createApplicant(ownerId, uniqueNationalId());
        Map<String, Object> payload = updatePayload("Changed Name");

        client.put().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(payload)
                .exchange()
                .expectStatus().isEqualTo(403);

        client.put().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .body(payload)
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("data").path("fullName").asText())
                        .isEqualTo("Changed Name"));
    }

    @Test
    void listRequiresAdminRole() {
        client.get().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(403);

        client.get().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("success").asBoolean()).isTrue();
                    assertThat(body.path("data").path("content").isArray()).isTrue();
                });
    }

    @Test
    void createDuplicateNationalIdReturns409() {
        String nationalId = uniqueNationalId();
        createApplicant(UUID.randomUUID(), nationalId);

        client.post().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(nationalId, "Another User"))
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_DUPLICATE_NATIONAL_ID"));
    }

    @Test
    void validationFailureReturns400() {
        Map<String, Object> payload = Map.of(
                "fullName", "",
                "dateOfBirth", "2004-05-20",
                "nationalId", "NID-INVALID",
                "email", "not-an-email",
                "phoneNumber", "0901234567"
        );

        client.post().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(payload)
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_VALIDATION_FAILED");
                    assertThat(body.path("fieldErrors").size()).isGreaterThan(0);
                });
    }

    @Test
    void notFoundReturns404() {
        client.get().uri("/api/applicants/{id}", UUID.randomUUID())
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(404)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText()).isEqualTo("APPLICANT_NOT_FOUND"));
    }

    @Test
    void createWithoutUserHeaderReturns403() {
        client.post().uri("/api/applicants")
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(uniqueNationalId(), "No Header"))
                .exchange()
                .expectStatus().isEqualTo(403)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText()).isEqualTo("APPLICANT_ACCESS_DENIED"));
    }

    @Test
    void concurrentCreateWithSameUserIdOnlyOneSucceeds() throws Exception {
        UUID userId = UUID.randomUUID();
        String firstNationalId = uniqueNationalId();
        String secondNationalId = uniqueNationalId();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Callable<Integer> firstTask = () ->
                    postForStatus(userId, firstNationalId, ready, start);
            Callable<Integer> secondTask = () ->
                    postForStatus(userId, secondNationalId, ready, start);
            Future<Integer> first = executor.submit(firstTask);
            Future<Integer> second = executor.submit(secondTask);

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            int firstStatus = first.get(30, TimeUnit.SECONDS);
            int secondStatus = second.get(30, TimeUnit.SECONDS);
            assertThat(List.of(firstStatus, secondStatus)).containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void createTwiceWithSameUserReturnsAlreadyHasProfile() {
        UUID userId = UUID.randomUUID();
        createApplicant(userId, uniqueNationalId());

        client.post().uri("/api/applicants")
                .header("X-User-Id", userId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(uniqueNationalId(), "Second Profile"))
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_ALREADY_HAS_PROFILE"));
    }

    @Test
    void getMeWithoutProfileReturns404() {
        client.get().uri("/api/applicants/me")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(404)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_NOT_FOUND"));
    }

    @Test
    void getByIdAndUpdateWithoutUserHeaderReturn403() {
        String applicantId = createApplicant(UUID.randomUUID(), uniqueNationalId());

        client.get().uri("/api/applicants/me")
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(403)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_ACCESS_DENIED"));

        client.get().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(403)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_ACCESS_DENIED"));

        client.put().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Roles", "ROLE_USER")
                .body(updatePayload("No Header"))
                .exchange()
                .expectStatus().isEqualTo(403)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_ACCESS_DENIED"));
    }

    @Test
    void listWithoutAdminRoleReturns403() {
        client.get().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .exchange()
                .expectStatus().isEqualTo(403)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_ACCESS_DENIED"));
    }

    @Test
    void invalidUuidPathVariableReturns400() {
        client.get().uri("/api/applicants/not-a-uuid")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText())
                            .isEqualTo("APPLICANT_INVALID_PATH_PARAMETER");
                    assertThat(body.path("message").asText()).contains("id");
                });
    }

    @Test
    void invalidUuidPathVariableAdadDaddReturnsInvalidPathParameterCode() {
        client.get().uri("/api/applicants/adad-dadd")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText())
                            .isEqualTo("APPLICANT_INVALID_PATH_PARAMETER");
                    assertThat(body.path("message").asText())
                            .contains("adad-dadd")
                            .contains("id")
                            .contains("UUID");
                });
    }

    @Test
    void updateWithInvalidBodyReturns400() {
        UUID ownerId = UUID.randomUUID();
        String applicantId = createApplicant(ownerId, uniqueNationalId());
        Map<String, Object> payload = Map.of(
                "fullName", "",
                "email", "not-an-email",
                "phoneNumber", "0901234567"
        );

        client.put().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", ownerId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(payload)
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_VALIDATION_FAILED");
                    assertThat(body.path("fieldErrors").has("fullName")).isTrue();
                    assertThat(body.path("fieldErrors").has("email")).isTrue();
                });
    }

    @Test
    void updateNotFoundReturns404() {
        client.put().uri("/api/applicants/{id}", UUID.randomUUID())
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .body(updatePayload("Missing"))
                .exchange()
                .expectStatus().isEqualTo(404)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_NOT_FOUND"));
    }

    @Test
    void malformedDateOfBirthReturns400() {
        Map<String, Object> payload = Map.of(
                "fullName", "Bad Date",
                "dateOfBirth", "not-a-date",
                "nationalId", uniqueNationalId(),
                "email", "baddate@example.com",
                "phoneNumber", "0901234567",
                "address", "Ha Noi"
        );

        client.post().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(payload)
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_VALIDATION_FAILED");
                    assertThat(body.path("message").asText())
                            .isEqualTo("Invalid value for field: dateOfBirth");
                    assertThat(body.path("fieldErrors").path("dateOfBirth").asText())
                            .isEqualTo("Invalid format, expected: LocalDate");
                });
    }

    @Test
    void malformedDateOfBirthReturnsFieldSpecificMessage() {
        Map<String, Object> payload = new java.util.HashMap<>(
                createPayload(uniqueNationalId(), "Bad Date Specific"));
        payload.put("dateOfBirth", "2004-99-99");

        client.post().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(payload)
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_VALIDATION_FAILED");
                    assertThat(body.path("message").asText())
                            .contains("dateOfBirth")
                            .isNotEqualTo("Request body is missing or malformed");
                    assertThat(body.path("fieldErrors").has("dateOfBirth")).isTrue();
                });
    }

    @Test
    void listSupportsPaginationAndSorting() {
        createApplicant(UUID.randomUUID(), uniqueNationalId(), "AAA Pagination Test");
        createApplicant(UUID.randomUUID(), uniqueNationalId(), "ZZZ Pagination Test");

        client.get().uri("/api/applicants?page=0&size=2&sort=fullName,asc")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> {
                    JsonNode data = body.path("data");
                    assertThat(data.path("size").asInt()).isEqualTo(2);
                    assertThat(data.path("number").asInt()).isEqualTo(0);
                    assertThat(data.path("totalElements").asLong()).isGreaterThanOrEqualTo(2);
                    JsonNode content = data.path("content");
                    assertThat(content.size()).isEqualTo(2);
                    assertThat(content.get(0).path("fullName").asText())
                            .isLessThanOrEqualTo(content.get(1).path("fullName").asText());
                });

        client.get().uri("/api/applicants?page=999&size=10")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("data").path("content").size()).isZero();
                    assertThat(body.path("data").path("totalElements").asLong()).isGreaterThanOrEqualTo(2);
                });
    }

    @Test
    void correlationIdFromHeaderIsEchoedInSuccessAndErrorResponses() {
        client.get().uri("/api/applicants/me")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .header("X-Correlation-Id", "corr-not-found-123")
                .exchange()
                .expectStatus().isEqualTo(404)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_NOT_FOUND");
                    assertThat(body.path("traceId").asText()).isEqualTo("corr-not-found-123");
                });

        UUID userId = UUID.randomUUID();
        client.post().uri("/api/applicants")
                .header("X-User-Id", userId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .header("X-Correlation-Id", "corr-create-123")
                .body(createPayload(uniqueNationalId(), "Correlation User"))
                .exchange()
                .expectStatus().isEqualTo(201)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("traceId").asText()).isEqualTo("corr-create-123"));
    }

    @Test
    void databaseUniqueConstraintsRejectDuplicateUserIdAndNationalId() {
        UUID ownerId = UUID.randomUUID();
        String nationalId = uniqueNationalId();
        createApplicant(ownerId, nationalId);

        assertThatThrownBy(() -> insertRawApplicant(UUID.randomUUID(), ownerId, uniqueNationalId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_applicants_user_id");

        assertThatThrownBy(() -> insertRawApplicant(UUID.randomUUID(), UUID.randomUUID(), nationalId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_applicants_national_id");
    }

    private int postForStatus(
            UUID userId,
            String nationalId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent request");
        }
        return client.post().uri("/api/applicants")
                .header("X-User-Id", userId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(nationalId, "Concurrent User"))
                .exchange()
                .returnResult()
                .getStatus()
                .value();
    }

    private String createApplicant(UUID userId, String nationalId) {
        return createApplicant(userId, nationalId, "Nguyen Van A");
    }

    private String createApplicant(UUID userId, String nationalId, String fullName) {
        JsonNode body = client.post().uri("/api/applicants")
                .header("X-User-Id", userId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(nationalId, fullName))
                .exchange()
                .expectStatus().isEqualTo(201)
                .expectBody(JsonNode.class)
                .returnResult()
                .getResponseBody();
        return body.path("data").path("id").asText();
    }

    private void insertRawApplicant(UUID id, UUID userId, String nationalId) {
        jdbcTemplate.update(
                "INSERT INTO applicants (id, user_id, full_name, date_of_birth, national_id, email, "
                        + "phone_number, address, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())",
                id, userId, "Raw User", LocalDate.of(2004, 5, 20), nationalId,
                "raw@example.com", "0901234567", "Ha Noi");
    }

    private Map<String, Object> createPayload(String nationalId, String fullName) {
        return Map.of(
                "fullName", fullName,
                "dateOfBirth", "2004-05-20",
                "nationalId", nationalId,
                "email", "applicant@example.com",
                "phoneNumber", "0901234567",
                "address", "Ha Noi"
        );
    }

    private Map<String, Object> updatePayload(String fullName) {
        return Map.of(
                "fullName", fullName,
                "dateOfBirth", "2003-01-15",
                "email", "updated@example.com",
                "phoneNumber", "0987654321",
                "address", "Ho Chi Minh City"
        );
    }

    private String uniqueNationalId() {
        return "NID" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
