package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.JsonTrees.parse;

/**
 * Asserts the generated {@code /v3/api-docs} for the operational endpoints against
 * specs/016-platform-info-metrics/contracts/operational-endpoints.md (016 FR-016, Principle XVIII).
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class OperationalOpenApiContractTest {

    private static final String PLATFORM = "Platform";

    @LocalServerPort
    private int port;

    private JsonNode root;

    @BeforeEach
    void fetchApiDocs() {
        String apiDocs = new TestRestTemplate().getForObject("http://localhost:" + port + "/v3/api-docs", String.class);
        root = parse(apiDocs);
    }

    @Test
    void platformTagReplacesTheFrameworkTag() {
        List<String> tags = new ArrayList<>();
        root.path("tags").forEach(tag -> tags.add(tag.path("name").asString()));

        assertThat(tags).contains(PLATFORM).doesNotContain("Actuator");
    }

    @Test
    void infoIsDocumentedAsBuildInformation() {
        JsonNode path = root.path("paths").path("/info");
        JsonNode operation = path.path("get");

        assertThat(path.propertyNames()).containsExactly("get");
        assertPlatformOperation(operation, "Build information");

        JsonNode content = operation.path("responses").path("200").path("content").path("application/json");
        assertThat(content.path("schema").path("$ref").asString()).isEqualTo("#/components/schemas/BuildInfoResponse");
        assertThat(content.path("example").path("build").path("name").asString()).isEqualTo("ctam-jomockapi");
        assertThat(content.path("example").path("git").path("commit").path("id").asString()).matches("[0-9a-f]{7}");

        JsonNode schema = root.path("components").path("schemas").path("BuildInfoResponse");
        assertThat(schema.path("properties").propertyNames()).containsExactly("build", "git");
    }

    @Test
    void prometheusIsDocumentedAsMetricsText() {
        JsonNode path = root.path("paths").path("/prometheus");
        JsonNode operation = path.path("get");

        assertThat(path.propertyNames()).containsExactly("get");
        assertPlatformOperation(operation, "Prometheus metrics");

        List<String> parameters = new ArrayList<>();
        operation.path("parameters").forEach(parameter -> {
            parameters.add(parameter.path("name").asString());
            assertThat(parameter.path("in").asString()).isEqualTo("query");
            assertThat(parameter.path("required").asBoolean(false)).isFalse();
            assertThat(parameter.path("description").asString()).isNotBlank();
        });
        assertThat(parameters).containsExactlyInAnyOrder("includedNames", "format");

        JsonNode content = operation.path("responses").path("200").path("content");
        assertThat(content.propertyNames()).containsExactly("text/plain");
        assertThat(content.path("text/plain").path("example").asString()).startsWith("# HELP ");
    }

    @ParameterizedTest
    @CsvSource({
        "/health, Platform health check, OUT_OF_SERVICE",
        "/health/liveness, Liveness, DOWN",
        "/health/readiness, Readiness, OUT_OF_SERVICE"
    })
    void healthEndpointsAreDocumentedWithTheHealthResponseSchemaAndA503(String path, String summary,
                                                                         String unavailable) {
        JsonNode item = root.path("paths").path(path);
        JsonNode operation = item.path("get");
        final String healthSchema = "#/components/schemas/HealthResponse";
        JsonNode properties = root.path("components").path("schemas").path("HealthResponse").path("properties");

        assertThat(item.propertyNames()).containsExactly("get");
        assertPlatformOperation(operation, summary);
        assertThat(properties.propertyNames()).containsExactly("status");
        assertThat(properties.path("status").path("type").asString()).isEqualTo("string");

        JsonNode up = operation.path("responses").path("200").path("content").path("application/json");
        assertThat(up.path("schema").path("$ref").asString()).isEqualTo(healthSchema);
        assertThat(up.path("example").path("status").asString()).isEqualTo("UP");

        JsonNode down = operation.path("responses").path("503").path("content").path("application/json");
        assertThat(down.path("schema").path("$ref").asString()).isEqualTo(healthSchema);
        assertThat(down.path("example").path("status").asString()).isEqualTo(unavailable);
    }

    private static void assertPlatformOperation(JsonNode operation, String summary) {
        assertThat(operation.path("summary").asString()).isEqualTo(summary);
        assertThat(operation.path("description").asString()).isNotBlank();
        assertThat(texts(operation.path("tags"))).containsExactly(PLATFORM);
        assertThat(operation.path("security").isMissingNode()).isTrue();
    }

    private static List<String> texts(JsonNode node) {
        List<String> values = new ArrayList<>();
        node.forEach(value -> values.add(value.asString()));
        return values;
    }
}
