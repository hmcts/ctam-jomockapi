package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.METHOD_NOT_ALLOWED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.NOT_ACCEPTABLE;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.RESOURCE_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ErrorResponseAssertions.assertErrorBody;

/**
 * {@code /health}, {@code /health/liveness} and {@code /health/readiness}: status-only JSON from the service's own
 * availability, {@code 503} when it isn't available, and the ordinary {@code 404} for every other path below
 * {@code /health/} (016 US4: FR-020 to FR-024, FR-027, AC-012 to AC-015). Availability is changed through the
 * framework's events rather than a real shutdown (research R-12); the context is discarded afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext
class HealthEndpointsIntegrationTest {

    private static final String UP = "{\"status\":\"UP\"}";

    private static final String VENDOR_JSON = "application/vnd.spring-boot.actuator.v3+json";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @AfterEach
    void restoreAvailability() {
        AvailabilityChangeEvent.publish(context, ReadinessState.ACCEPTING_TRAFFIC);
        AvailabilityChangeEvent.publish(context, LivenessState.CORRECT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/health", "/health/liveness", "/health/readiness"})
    void ac012AnswersExactlyUpAsJsonWithoutAToken(String path) throws Exception {
        MockHttpServletResponse response = perform(get(path));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).isEqualTo(UP);
        assertThat(response.getHeader("X-Correlation-Id")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/health", "/health/liveness", "/health/readiness"})
    void fr027AnswersTheVendorTypeOnlyWhenAskedForWithTheSameBody(String path) throws Exception {
        MockHttpServletResponse vendor = perform(get(path).header(HttpHeaders.ACCEPT, VENDOR_JSON));
        MockHttpServletResponse any = perform(get(path).header(HttpHeaders.ACCEPT, "*/*"));
        MockHttpServletResponse html = perform(get(path).header(HttpHeaders.ACCEPT, "text/html"));

        assertThat(vendor.getContentType()).startsWith(VENDOR_JSON);
        assertThat(vendor.getContentAsString()).isEqualTo(UP);
        assertThat(any.getContentType()).startsWith("application/json");
        assertThat(html.getStatus()).isEqualTo(406);
        assertErrorBody(html.getContentAsString(), NOT_ACCEPTABLE);
    }

    @Test
    void ac013ReadinessAndHealthReportOutOfServiceWhileRefusingTraffic() throws Exception {
        AvailabilityChangeEvent.publish(context, ReadinessState.REFUSING_TRAFFIC);

        assertStatus("/health/readiness", 503, "OUT_OF_SERVICE");
        assertStatus("/health", 503, "OUT_OF_SERVICE");
        assertStatus("/health/liveness", 200, "UP");
        // The probes' healthcheck is not affected (SC-007).
        MockHttpServletResponse healthcheck = perform(get("/api/v1/healthcheck"));
        assertThat(healthcheck.getStatus()).isEqualTo(200);
        assertThat(healthcheck.getContentAsString()).isEqualTo("{\"status\":\"ok\"}");
    }

    @Test
    void fr023LivenessAndHealthReportDownWhenBroken() throws Exception {
        AvailabilityChangeEvent.publish(context, LivenessState.BROKEN);

        assertStatus("/health/liveness", 503, "DOWN");
        assertStatus("/health", 503, "DOWN");
        assertStatus("/health/readiness", 200, "UP");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/health", "/health/liveness", "/health/readiness"})
    void ac014RevealsOnlyTheStatus(String path) throws Exception {
        String body = perform(get(path)).getContentAsString();

        assertThat(body).doesNotContain("components", "details", "groups", "diskSpace", "ping");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer test-token", "Bearer wrong"})
    void ec002IgnoresAnyAuthorizationHeader(String authorization) throws Exception {
        for (String path : new String[] {"/health", "/health/liveness", "/health/readiness"}) {
            assertThat(perform(get(path).header(HttpHeaders.AUTHORIZATION, authorization)).getStatus())
                    .as(path).isEqualTo(200);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/health", "/health/liveness", "/health/readiness"})
    void ac011RefusesAPost(String path) throws Exception {
        MockHttpServletResponse response = perform(post(path));

        assertThat(response.getStatus()).isEqualTo(405);
        assertThat(response.getHeader(HttpHeaders.ALLOW)).isEqualTo("GET");
        assertErrorBody(response.getContentAsString(), METHOD_NOT_ALLOWED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/health/diskSpace", "/health/ping", "/health/anything"})
    void ac015OtherHealthPathsGiveTheOrdinary404(String path) throws Exception {
        MockHttpServletResponse response = perform(get(path).header("X-Correlation-Id", "health-404"));

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentType()).startsWith("application/json");
        JsonNode body = assertErrorBody(response.getContentAsString(), RESOURCE_NOT_FOUND);
        assertThat(body.get("traceId").asString()).isEqualTo("health-404");
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("health-404");
    }

    private void assertStatus(String path, int status, String healthStatus) throws Exception {
        MockHttpServletResponse response = perform(get(path));

        assertThat(response.getStatus()).as(path).isEqualTo(status);
        assertThat(response.getContentAsString()).as(path).isEqualTo("{\"status\":\"" + healthStatus + "\"}");
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }
}
