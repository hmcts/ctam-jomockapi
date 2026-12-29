package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import uk.gov.hmcts.ctam.jo.testsupport.JsonTrees;
import uk.gov.hmcts.ctam.jo.testsupport.TestTarget;

import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.APPOINTMENT_TITLES;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.DELETED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.LEAVERS;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.PEOPLE;

/**
 * Checks that a copy of the service is up and serving: the health checks and operational endpoints answer (016
 * FR-018), one reference-data route, one People route and the leavers route answer with the token, and requests
 * without a valid token are refused. It runs in-process in the
 * {@code smokeTest} suite and, through the {@code smoke} Gradle task, against the deployed copy at {@code TEST_URL}
 * (014 FR-016). It deliberately has no response-time limit: the latency guards stay in-process (014 EC-005).
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class DeploymentSmokeTest {

    /**
     * The built-in local development token, which a deployed copy must refuse (014 FR-012).
     */
    private static final String LOCAL_DEVELOPMENT_TOKEN = "local-dev-token";

    @LocalServerPort
    private int port;

    private final TestRestTemplate restTemplate = new TestRestTemplate();

    @Test
    void platformHealthCheckIsUp() {
        // The HMCTS Jenkins pipeline polls this path after every preview deploy (014 research R-15).
        ResponseEntity<String> response = get("/health", null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(JsonTrees.parse(response.getBody()).get("status").asString()).isEqualTo("UP");
    }

    @Test
    void referenceDataIsServed() {
        assertThat(get(APPOINTMENT_TITLES, TestTarget.token()).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void peopleAreServed() {
        assertThat(get(PEOPLE + "?updated_since=2000-01-01", TestTarget.token()).getStatusCode().value())
                .isEqualTo(200);
    }

    @Test
    void leaversAreServed() {
        // 017 FR-056: a token-authenticated search returns a page of leavers.
        ResponseEntity<String> response = get(LEAVERS + "?left_since=2000-01-01", TestTarget.token());

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(JsonTrees.parse(response.getBody()).propertyNames()).containsExactly("results", "pagination");
    }

    @Test
    void deletedRecordsAreServed() {
        // 018 FR-056: a token-authenticated search returns a page of deleted records.
        ResponseEntity<String> response = get(DELETED + "?deleted_since=2000-01-01", TestTarget.token());

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(JsonTrees.parse(response.getBody()).propertyNames()).containsExactly("results", "pagination");
    }

    @Test
    void livenessAndReadinessAreUp() {
        // The standard HMCTS health paths (016 US4, FR-018).
        for (String path : List.of("/health/liveness", "/health/readiness")) {
            ResponseEntity<String> response = get(path, null);

            assertThat(response.getStatusCode().value()).as(path).isEqualTo(200);
            assertThat(JsonTrees.parse(response.getBody()).get("status").asString()).as(path).isEqualTo("UP");
        }
    }

    @Test
    void infoNamesTheBuild() {
        // Operators read this to see which build a copy runs (016 US1, FR-018).
        ResponseEntity<String> response = get("/info", null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(JsonTrees.parse(response.getBody()).get("build").get("name").asString()).isEqualTo("ctam-jomockapi");
    }

    @Test
    void prometheusServesMetrics() {
        // The metrics a scraper would collect (016 US2, FR-018).
        ResponseEntity<String> response = get("/prometheus", null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).contains("process_uptime_seconds");
    }

    @Test
    void managementPathsAreNotExposed() {
        // Nothing but the operational endpoints may be reachable on a deployed copy (016 FR-011, FR-018).
        for (String path : List.of("/env", "/actuator", "/actuator/health", "/heapdump")) {
            assertThat(get(path, null).getStatusCode().value()).as(path).isEqualTo(404);
        }
    }

    @Test
    void requestWithoutTokenIsRefused() {
        assertThat(get(APPOINTMENT_TITLES, null).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void localDevelopmentTokenIsRefused() {
        // A local copy run by hand accepts only the local development token, so there is nothing to check. A copy
        // given other tokens as well (a deployed one, whose tokens come from Key Vault) must never accept it: say so
        // plainly instead of failing on the status code (015 FR-003).
        List<String> tokens = TestTarget.tokens();
        assumeFalse(tokens.equals(List.of(LOCAL_DEVELOPMENT_TOKEN)),
                    "the copy accepts only the local development token");
        assertThat(tokens)
                .as("the copy's tokens (TEST_BEARER_TOKEN) include the local development token, "
                        + "which a deployed copy must never accept")
                .doesNotContain(LOCAL_DEVELOPMENT_TOKEN);

        assertThat(get(APPOINTMENT_TITLES, LOCAL_DEVELOPMENT_TOKEN).getStatusCode().value()).isEqualTo(401);
    }

    /**
     * A GET to the path on the target copy; a null token sends no {@code Authorization} header.
     */
    private ResponseEntity<String> get(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(URI.create(TestTarget.baseUrl(port) + path), HttpMethod.GET,
                                     new HttpEntity<>(headers), String.class);
    }
}
