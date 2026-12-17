package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.ctam.jo.testsupport.OperationalPaths;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.RESOURCE_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.UNAUTHORIZED;
import static uk.gov.hmcts.ctam.jo.testsupport.ErrorResponseAssertions.assertErrorBody;
import static uk.gov.hmcts.ctam.jo.testsupport.TestTokens.BEARER_TOKEN;

/**
 * No management capability beyond the operational endpoints is reachable, and the old healthcheck is no longer
 * served (016 US3: FR-011, FR-013, AC-010, EC-004, EC-011; D-9 removed {@code /api/v1/healthcheck}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ManagementExposureIntegrationTest {

    static final List<String> BLOCKED = OperationalPaths.BLOCKED;

    private static final String REMOVED_HEALTHCHECK = "/api/v1/healthcheck";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConfigurableApplicationContext context;

    @ParameterizedTest
    @FieldSource("BLOCKED")
    void ac010OtherManagementPathsGiveTheOrdinary404(String path) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get(path).header("X-Correlation-Id", "blocked-1"))
                .andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentType()).startsWith("application/json");
        JsonNode body = assertErrorBody(response.getContentAsString(), RESOURCE_NOT_FOUND);
        assertThat(body.get("traceId").asString()).isEqualTo("blocked-1");
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("blocked-1");
        assertThat(response.getContentAsString()).doesNotContain("_links");
    }

    @ParameterizedTest
    @FieldSource("BLOCKED")
    void ac010NoManagementPathAcceptsAPost(String path) throws Exception {
        int status = mockMvc.perform(post(path)).andReturn().getResponse().getStatus();

        assertThat(status).isIn(404, 405);
        assertThat(context.isRunning()).as("POST %s must not stop the application", path).isTrue();
    }

    @Test
    void d9TheRemovedHealthcheckNeedsATokenLikeAnyApiPath() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get(REMOVED_HEALTHCHECK)
                        .header("X-Correlation-Id", "probe-1"))
                .andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(401);
        assertErrorBody(response.getContentAsString(), UNAUTHORIZED);
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("probe-1");
    }

    @Test
    void d9TheRemovedHealthcheckIsTheOrdinary404WithAToken() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get(REMOVED_HEALTHCHECK)
                        .header("Authorization", BEARER_TOKEN))
                .andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(404);
        assertErrorBody(response.getContentAsString(), RESOURCE_NOT_FOUND);
    }
}
