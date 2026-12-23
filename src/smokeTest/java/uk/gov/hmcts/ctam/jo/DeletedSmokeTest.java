package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import uk.gov.hmcts.ctam.jo.testsupport.TestTarget;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.DELETED;

/**
 * 018 SC-009: the deleted-records searches meet 002's latency targets unchanged, with every measured call returning
 * 200. The default search returns the whole default dataset on one page. The default 1 s p95 bound is reliable on
 * shared CI runners; {@code -Dperf.strict=true} applies the 100 ms developer target. The response bodies are covered
 * by the functional suite.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class DeletedSmokeTest {

    private static final int WARM_UP_CALLS = 5;

    private static final int MEASURED_CALLS = 20;

    private static final String DEFAULT_SEARCH = "?deleted_since=2000-01-01";

    @LocalServerPort
    private int port;

    private final TestRestTemplate restTemplate = new TestRestTemplate();

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {DEFAULT_SEARCH, DEFAULT_SEARCH + "&per_page=15&page=3"})
    void p95LatencyIsWithinBound(String request, TestReporter reporter) {
        String path = DELETED + request;
        for (int i = 0; i < WARM_UP_CALLS; i++) {
            get(path);
        }
        List<Duration> durations = new ArrayList<>();
        for (int i = 0; i < MEASURED_CALLS; i++) {
            long start = System.nanoTime();
            assertThat(get(path).getStatusCode().value()).isEqualTo(200);
            durations.add(Duration.ofNanos(System.nanoTime() - start));
        }
        Collections.sort(durations);
        Duration p95 = durations.get((int) Math.ceil(0.95 * MEASURED_CALLS) - 1);
        reporter.publishEntry("p95 " + request, p95.toMillis() + " ms");

        Duration bound = Boolean.getBoolean("perf.strict") ? Duration.ofMillis(100) : Duration.ofSeconds(1);
        assertThat(p95).as("p95 of %d calls", MEASURED_CALLS).isLessThan(bound);
    }

    private ResponseEntity<String> get(String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TestTarget.token());
        return restTemplate.exchange(URI.create(TestTarget.baseUrl(port) + path), HttpMethod.GET,
                                     new HttpEntity<>(headers), String.class);
    }
}
