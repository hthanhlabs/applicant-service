package com.thanhnguyen.applicantservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@ActiveProfiles("test")
class ApplicantWebTest {

    @Autowired
    private RestTestClient client;

    @Test
    void createGetMeGetByIdUpdateAndListFlow() {
        UUID ownerId = UUID.randomUUID();
        String nationalId = uniqueNationalId();
        Map<String, Object> createPayload = createPayload(nationalId);
        createPayload.put("userId", UUID.randomUUID().toString());

        JsonNode created = client.post().uri("/api/applicants")
                .header("X-User-Id", ownerId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .header("X-Correlation-Id", "web-correlation-1")
                .body(createPayload)
                .exchange()
                .expectStatus().isEqualTo(201)
                .expectBody(JsonNode.class)
                .returnResult()
                .getResponseBody();
        assertThat(created).isNotNull();
        assertThat(created.path("code").asText()).isEqualTo("APPLICANT_CREATE_SUCCESS");
        assertThat(created.path("traceId").asText()).isEqualTo("web-correlation-1");
        assertThat(created.path("data").path("userId").asText()).isEqualTo(ownerId.toString());
        String applicantId = created.path("data").path("id").asText();

        client.get().uri("/api/applicants/me")
                .header("X-User-Id", ownerId.toString())
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_FETCH_SUCCESS");
                    assertThat(body.path("data").path("id").asText()).isEqualTo(applicantId);
                });

        client.get().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("data").path("id").asText()).isEqualTo(applicantId));

        Map<String, Object> updatePayload = updatePayload("Web Updated");
        updatePayload.put("nationalId", "NIDHACK9999");
        client.put().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", ownerId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(updatePayload)
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_UPDATE_SUCCESS");
                    assertThat(body.path("data").path("fullName").asText()).isEqualTo("Web Updated");
                    assertThat(body.path("data").path("nationalId").asText()).isEqualTo(nationalId);
                });

        client.get().uri("/api/applicants?page=0&size=2&sort=fullName,asc")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(200)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_LIST_SUCCESS");
                    assertThat(body.path("data").path("content").isArray()).isTrue();
                    assertThat(body.path("data").path("size").asInt()).isEqualTo(2);
                });
    }

    @Test
    void errorResponsesFollowImplementedMapping() {
        UUID ownerId = UUID.randomUUID();
        String nationalId = uniqueNationalId();
        String applicantId = createApplicant(ownerId, nationalId);

        client.post().uri("/api/applicants")
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(uniqueNationalId()))
                .exchange()
                .expectStatus().isEqualTo(403)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_ACCESS_DENIED"));

        client.post().uri("/api/applicants")
                .header("X-User-Id", ownerId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(uniqueNationalId()))
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_ALREADY_HAS_PROFILE"));

        client.post().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(nationalId))
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_DUPLICATE_NATIONAL_ID"));

        client.post().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(Map.of(
                        "fullName", "",
                        "dateOfBirth", "2004-05-20",
                        "nationalId", "NIDX",
                        "email", "not-an-email",
                        "phoneNumber", "0901234567"))
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText()).isEqualTo("APPLICANT_VALIDATION_FAILED");
                    assertThat(body.path("fieldErrors").has("fullName")).isTrue();
                    assertThat(body.path("fieldErrors").has("email")).isTrue();
                });

        Map<String, Object> badDatePayload = createPayload(uniqueNationalId());
        badDatePayload.put("dateOfBirth", "not-a-date");
        client.post().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(badDatePayload)
                .exchange()
                .expectStatus().isEqualTo(400)
                .expectBody(JsonNode.class)
                .value(body -> {
                    assertThat(body.path("code").asText())
                            .isEqualTo("APPLICANT_VALIDATION_FAILED");
                    assertThat(body.path("message").asText()).contains("dateOfBirth");
                });

        client.get().uri("/api/applicants/me")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(404)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_NOT_FOUND"));

        client.get().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(403)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_ACCESS_DENIED"));

        client.put().uri("/api/applicants/{id}", applicantId)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(updatePayload("Denied"))
                .exchange()
                .expectStatus().isEqualTo(403);

        client.put().uri("/api/applicants/{id}", UUID.randomUUID())
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_ADMIN")
                .body(updatePayload("Missing"))
                .exchange()
                .expectStatus().isEqualTo(404)
                .expectBody(JsonNode.class)
                .value(body -> assertThat(body.path("code").asText())
                        .isEqualTo("APPLICANT_NOT_FOUND"));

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

        client.get().uri("/api/applicants")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ROLE_USER")
                .exchange()
                .expectStatus().isEqualTo(403);

        client.get().uri("/api/applicants")
                .header("X-User-Roles", "ROLE_ADMIN")
                .exchange()
                .expectStatus().isEqualTo(200);
    }

    private String createApplicant(UUID userId, String nationalId) {
        JsonNode body = client.post().uri("/api/applicants")
                .header("X-User-Id", userId.toString())
                .header("X-User-Roles", "ROLE_USER")
                .body(createPayload(nationalId))
                .exchange()
                .expectStatus().isEqualTo(201)
                .expectBody(JsonNode.class)
                .returnResult()
                .getResponseBody();
        return body.path("data").path("id").asText();
    }

    private Map<String, Object> createPayload(String nationalId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("fullName", "Nguyen Van A");
        payload.put("dateOfBirth", "2004-05-20");
        payload.put("nationalId", nationalId);
        payload.put("email", "web@example.com");
        payload.put("phoneNumber", "0901234567");
        payload.put("address", "Ha Noi");
        return payload;
    }

    private Map<String, Object> updatePayload(String fullName) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("fullName", fullName);
        payload.put("dateOfBirth", "2003-01-15");
        payload.put("email", "web.updated@example.com");
        payload.put("phoneNumber", "0987654321");
        payload.put("address", "Ho Chi Minh");
        return payload;
    }

    private String uniqueNationalId() {
        return "NID" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
