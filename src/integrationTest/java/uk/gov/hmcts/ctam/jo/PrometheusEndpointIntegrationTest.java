package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.METHOD_NOT_ALLOWED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.NOT_ACCEPTABLE;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.APPOINTMENT_TITLES;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.PEOPLE;
import static uk.gov.hmcts.ctam.jo.testsupport.ErrorResponseAssertions.assertErrorBody;
import static uk.gov.hmcts.ctam.jo.testsupport.TestTokens.BEARER_TOKEN;

/**
 * {@code GET /prometheus}: JVM, process and HTTP metrics in the Prometheus text format, every series labelled with
 * the application, and no caller-supplied value in any label (016 US2: FR-004 to FR-007, FR-010, FR-012).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PrometheusEndpointIntegrationTest {

    private static final String PROMETHEUS = "/prometheus";

    private static final String REQUESTS = "http_server_requests_seconds_count";

    private static final Pattern URI_LABEL = Pattern.compile("uri=\"([^\"]*)\"");

    /**
     * The only {@code uri} values an HTTP request series may carry: route templates, the framework's fixed values for
     * requests that matched no route ({@code /**}), were refused before routing ({@code UNKNOWN}) or were answered
     * {@code 404} before routing ({@code NOT_FOUND}, as unknown health paths are), and the operational paths.
     */
    private static final Set<String> FIXED_URIS = Set.of("UNKNOWN", "NOT_FOUND", "/**", "/health", "/health/**",
                                                         "/info", "/prometheus", "/api/v1/healthcheck",
                                                         "/v3/api-docs");

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"", "*/*", "text/plain"})
    void ac004ServesPrometheusTextWithoutAToken(String accept) throws Exception {
        MockHttpServletRequestBuilder request = get(PROMETHEUS);
        if (!accept.isEmpty()) {
            request.header(HttpHeaders.ACCEPT, accept);
        }

        MockHttpServletResponse response = perform(request);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).startsWith("text/plain").contains("version=0.0.4");
        assertThat(response.getHeader("X-Correlation-Id")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "text/html"})
    void refusesATypeItCannotProduceWithTheSharedError(String accept) throws Exception {
        MockHttpServletResponse response = perform(get(PROMETHEUS).header(HttpHeaders.ACCEPT, accept));

        assertThat(response.getStatus()).isEqualTo(406);
        assertErrorBody(response.getContentAsString(), NOT_ACCEPTABLE);
    }

    @Test
    void ac005IncludesJvmProcessAndHttpMetrics() throws Exception {
        perform(get("/api/v1/healthcheck"));

        String metrics = scrape();

        for (String family : List.of("jvm_memory_used_bytes", "jvm_gc_pause_seconds", "jvm_threads_live_threads",
                                     "process_cpu_usage", "process_uptime_seconds", "http_server_requests_seconds")) {
            assertThat(metrics).as(family).containsPattern("(?m)^# TYPE " + family + " ");
        }
    }

    @Test
    void fr006EverySeriesCarriesTheApplicationLabel() throws Exception {
        assertThat(series(scrape())).isNotEmpty()
                .allSatisfy(line -> assertThat(line).contains("application=\"ctam-jomockapi\""));
    }

    @Test
    void ac006CountsRequestsByMethodRouteTemplateAndStatus() throws Exception {
        perform(get(PEOPLE + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, BEARER_TOKEN));
        perform(get(APPOINTMENT_TITLES).header(HttpHeaders.AUTHORIZATION, BEARER_TOKEN));
        perform(get(APPOINTMENT_TITLES));

        List<String> requests = requestSeries(scrape());

        assertThat(requests).anySatisfy(line -> assertThat(line)
                .contains("method=\"GET\"", "status=\"404\"", "uri=\"/api/v1/people/{id}\""));
        assertThat(requests).anySatisfy(line -> assertThat(line)
                .contains("method=\"GET\"", "status=\"200\"", "uri=\"/api/v1/reference_data/{attribute_name}\""));
        assertThat(requests).anySatisfy(line -> assertThat(line).contains("status=\"401\""));
    }

    @Test
    void ac007NoCallerSuppliedValueAppearsInAnyLabel() throws Exception {
        final String personId = UUID.randomUUID().toString();
        final String unknownType = "zzz" + UUID.randomUUID().toString().substring(0, 8);
        final String unknownPath = "/scan-" + UUID.randomUUID();
        perform(get(PEOPLE + "/" + personId).header(HttpHeaders.AUTHORIZATION, BEARER_TOKEN));
        perform(get(PEOPLE + "/not-a-uuid").header(HttpHeaders.AUTHORIZATION, BEARER_TOKEN));
        perform(get("/api/v1/reference_data/" + unknownType).header(HttpHeaders.AUTHORIZATION, BEARER_TOKEN));
        perform(get(unknownPath));

        String metrics = scrape();

        assertThat(metrics).doesNotContain(personId, "not-a-uuid", unknownType, unknownPath);
        assertThat(uris(metrics)).allSatisfy(uri -> assertThat(FIXED_URIS.contains(uri) || uri.contains("{"))
                .as("uri label %s is a template or a fixed value", uri).isTrue());
    }

    @Test
    void ec005UnknownPathsAddNoSeries() throws Exception {
        perform(get("/scan-warm-up"));
        int before = requestSeries(scrape()).size();

        // SC-006 asks for 10,000 distinct unknown paths; 200 show the same thing, since every one shares one label.
        for (int i = 0; i < 200; i++) {
            perform(get("/scan-" + UUID.randomUUID()));
        }

        assertThat(requestSeries(scrape())).hasSize(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {BEARER_TOKEN, "Bearer wrong"})
    void ec002IgnoresAnyAuthorizationHeader(String authorization) throws Exception {
        assertThat(perform(get(PROMETHEUS).header(HttpHeaders.AUTHORIZATION, authorization)).getStatus())
                .isEqualTo(200);
    }

    @Test
    void ac011RefusesAPost() throws Exception {
        MockHttpServletResponse response = perform(post(PROMETHEUS));

        assertThat(response.getStatus()).isEqualTo(405);
        assertThat(response.getHeader(HttpHeaders.ALLOW)).isEqualTo("GET");
        assertErrorBody(response.getContentAsString(), METHOD_NOT_ALLOWED);
    }

    private String scrape() throws Exception {
        MockHttpServletResponse response = perform(get(PROMETHEUS));
        assertThat(response.getStatus()).isEqualTo(200);
        return response.getContentAsString();
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private static List<String> series(String metrics) {
        return metrics.lines().filter(line -> !line.isBlank() && !line.startsWith("#")).toList();
    }

    private static List<String> requestSeries(String metrics) {
        return series(metrics).stream().filter(line -> line.startsWith(REQUESTS + "{")).toList();
    }

    private static Set<String> uris(String metrics) {
        return requestSeries(metrics).stream().map(line -> {
            Matcher matcher = URI_LABEL.matcher(line);
            assertThat(matcher.find()).as("uri label in %s", line).isTrue();
            return matcher.group(1);
        }).collect(Collectors.toSet());
    }
}
