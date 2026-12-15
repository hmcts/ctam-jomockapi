package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.RESOURCE_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.assertError;

/**
 * The health endpoints over real HTTP, in-process or against a deployed copy (016 US4, AC-012, AC-015).
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class HealthEndpointsFunctionalTest {

    @LocalServerPort
    private int port;

    private final ReferenceDataHttp http = new ReferenceDataHttp(() -> port);

    @ParameterizedTest
    @ValueSource(strings = {"/health", "/health/liveness", "/health/readiness"})
    void ac012AnswersExactlyUpWithoutAToken(String path) {
        ResponseEntity<String> response = http.send(HttpMethod.GET, path, null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getContentType()).hasToString("application/json");
        assertThat(response.getBody()).isEqualTo("{\"status\":\"UP\"}");
        assertThat(response.getHeaders().containsHeader("X-Correlation-Id")).isFalse();
    }

    @Test
    void ac015OtherHealthPathsGiveTheOrdinary404() {
        assertError(http.send(HttpMethod.GET, "/health/diskSpace", null), 404, RESOURCE_NOT_FOUND);
    }
}
