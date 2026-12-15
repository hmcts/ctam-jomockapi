package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

/**
 * {@code GET /prometheus} over real HTTP, in-process or against a deployed copy (016 US2, SC-002).
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class PrometheusEndpointFunctionalTest {

    /**
     * A sample line of the Prometheus text format: a metric name, optional labels and a value.
     */
    private static final Pattern SAMPLE = Pattern.compile("[a-zA-Z_:][a-zA-Z0-9_:]*(\\{.*})? \\S+");

    @LocalServerPort
    private int port;

    private final ReferenceDataHttp http = new ReferenceDataHttp(() -> port);

    @Test
    void ac004ServesParseableMetricsWithoutAToken() {
        ResponseEntity<String> response = http.send(HttpMethod.GET, "/prometheus", null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getContentType()).isNotNull();
        assertThat(response.getHeaders().getContentType().toString()).startsWith("text/plain");
        assertThat(response.getHeaders().containsHeader("X-Correlation-Id")).isFalse();
        assertThat(response.getBody()).contains("process_uptime_seconds{application=\"ctam-jomockapi\"");
        assertThat(response.getBody().lines().filter(line -> !line.isBlank()))
                .allSatisfy(line -> assertThat(line.startsWith("# HELP ") || line.startsWith("# TYPE ")
                                               || SAMPLE.matcher(line).matches())
                        .as("parseable line: %s", line).isTrue());
    }
}
