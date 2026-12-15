package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.ctam.jo.testsupport.JsonTrees;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.METHOD_NOT_ALLOWED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.NOT_ACCEPTABLE;
import static uk.gov.hmcts.ctam.jo.testsupport.ErrorResponseAssertions.assertErrorBody;
import static uk.gov.hmcts.ctam.jo.testsupport.TestTokens.BEARER_TOKEN;

/**
 * {@code GET /info}: the build and git details recorded in the jar, and nothing else (016 US1, FR-001 to FR-003,
 * FR-007 to FR-009, FR-012, FR-026, FR-027).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InfoEndpointIntegrationTest {

    private static final String INFO = "/info";

    private static final String VENDOR_JSON = "application/vnd.spring-boot.actuator.v3+json";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void ac001NamesTheBuildWithoutAToken() throws Exception {
        MockHttpServletResponse response = perform(get(INFO));

        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode body = JsonTrees.parse(response.getContentAsString());
        // git is present only when the build ran in a git checkout and so wrote git.properties (FR-003, EC-001).
        if (gitDetailsRecorded()) {
            assertThat(body.propertyNames()).containsExactlyInAnyOrder("build", "git");
        } else {
            assertThat(body.propertyNames()).containsExactly("build");
        }

        JsonNode build = body.get("build");
        assertThat(build.propertyNames()).containsExactlyInAnyOrder("name", "artifact", "group", "version", "time");
        assertThat(build.get("name").asString()).isEqualTo("ctam-jomockapi");
        assertThat(build.get("artifact").asString()).isEqualTo("ctam-jomockapi");
        assertThat(build.get("group").asString()).isEqualTo("uk.gov.hmcts.ctam.jo");
        assertThat(build.get("version").asString()).isEqualTo("0.0.1");
        assertThat(Instant.parse(build.get("time").asString())).isBefore(Instant.now());
    }

    @Test
    void ac001NamesTheCommitWhenTheBuildRecordedIt() throws Exception {
        assumeTrue(gitDetailsRecorded(), "the build ran outside a git checkout, so /info has no git details");

        JsonNode git = JsonTrees.parse(perform(get(INFO)).getContentAsString()).get("git");

        assertThat(git.propertyNames()).containsExactlyInAnyOrder("branch", "commit");
        assertThat(git.get("branch").asString()).isNotBlank();
        JsonNode commit = git.get("commit");
        assertThat(commit.propertyNames()).containsExactlyInAnyOrder("id", "time");
        assertThat(commit.get("id").asString()).matches("[0-9a-f]{7}");
        assertThat(Instant.parse(commit.get("time").asString())).isBefore(Instant.now());
    }

    @Test
    void ac003RevealsNoSecretOrSetting() throws Exception {
        String body = perform(get(INFO)).getContentAsString();

        assertThat(body).doesNotContain("test-token", "local-dev-token", "JO_SECURITY", "/Users/", "/mnt/",
                                        "/home/", "java.version", "os.name")
                        .doesNotContainIgnoringCase("password")
                        .doesNotContainIgnoringCase("secret");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "*/*", "application/json", "application/json, text/plain, */*"})
    void fr027AnswersPlainJsonUnlessTheVendorTypeIsAskedFor(String accept) throws Exception {
        MockHttpServletRequestBuilder request = get(INFO);
        if (!accept.isEmpty()) {
            request.header(HttpHeaders.ACCEPT, accept);
        }

        MockHttpServletResponse response = perform(request);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).startsWith("application/json");
    }

    @Test
    void fr027AnswersTheVendorTypeWhenAskedFor() throws Exception {
        MockHttpServletResponse response = perform(get(INFO).header(HttpHeaders.ACCEPT, VENDOR_JSON));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).startsWith(VENDOR_JSON);
    }

    @Test
    void fr027RefusesATypeItCannotProduceWithTheSharedError() throws Exception {
        MockHttpServletResponse response = perform(get(INFO).header(HttpHeaders.ACCEPT, "text/html"));

        assertThat(response.getStatus()).isEqualTo(406);
        assertErrorBody(response.getContentAsString(), NOT_ACCEPTABLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {BEARER_TOKEN, "Bearer wrong", "Basic abc"})
    void ec002IgnoresAnyAuthorizationHeader(String authorization) throws Exception {
        assertThat(perform(get(INFO).header(HttpHeaders.AUTHORIZATION, authorization)).getStatus()).isEqualTo(200);
    }

    @Test
    void ec003HasNoCorrelationIdEvenWhenOneIsSent() throws Exception {
        MockHttpServletResponse response = perform(get(INFO).header("X-Correlation-Id", "info-123"));

        assertThat(response.getHeader("X-Correlation-Id")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    void ac011RefusesEveryMethodButGet(String method) throws Exception {
        MockHttpServletResponse response = perform(request(HttpMethod.valueOf(method), INFO));

        assertThat(response.getStatus()).isEqualTo(405);
        assertThat(response.getHeader(HttpHeaders.ALLOW)).isEqualTo("GET");
        assertErrorBody(response.getContentAsString(), METHOD_NOT_ALLOWED);
    }

    private static boolean gitDetailsRecorded() {
        return InfoEndpointIntegrationTest.class.getResource("/git.properties") != null;
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }
}
