package uk.gov.hmcts.ctam.jo.config;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uk.gov.hmcts.ctam.jo.domain.BuildInfoResponse;
import uk.gov.hmcts.ctam.jo.domain.HealthResponse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.TEXT_PLAIN_VALUE;

/**
 * Documents the operational endpoints the management framework serves: health, liveness, readiness, build
 * information and metrics (016 FR-016, research R-10). springdoc lists the framework's endpoints with untyped
 * bodies under an {@code Actuator} tag; this customiser groups them under {@link #PLATFORM_TAG} with no security
 * requirement, since none needs a token (016 FR-007), and gives each a summary, description, schema and example
 * from specs/016-platform-info-metrics/contracts/operational-endpoints.md.
 */
@Configuration
public class OperationalOpenApiConfig {

    public static final String PLATFORM_TAG = "Platform";

    static final String FRAMEWORK_TAG = "Actuator";

    static final String PLATFORM_TAG_DESCRIPTION = "Unauthenticated operational endpoints: health, build information "
            + "and metrics. Outside the E-Links contract.";

    private static final String SCHEMAS = "#/components/schemas/";

    /**
     * How each framework-served path is documented. {@code /api/v1/healthcheck} is a controller route and keeps its
     * own documentation.
     */
    private static final Map<String, Consumer<Operation>> DOCUMENTERS = Map.of(
            ApiPaths.PLATFORM_HEALTH, operation -> documentHealth(operation, "Platform health check",
                    "The service's own availability: `UP` while it is running and accepting traffic. The HMCTS "
                    + "Jenkins pipeline checks this path after every deploy. Since 016 it answers `UP` (it answered "
                    + "`ok` before). It reports only the status: no components, details or groups. Needs no token.",
                    "OUT_OF_SERVICE"),
            ApiPaths.HEALTH_LIVENESS, operation -> documentHealth(operation, "Liveness",
                    "Whether the application is running correctly: `UP`, or `DOWN` with 503 when it is broken. "
                    + "Needs no token.", "DOWN"),
            ApiPaths.HEALTH_READINESS, operation -> documentHealth(operation, "Readiness",
                    "Whether the application is accepting traffic: `UP`, or `OUT_OF_SERVICE` with 503 while it is "
                    + "starting or shutting down. Needs no token.", "OUT_OF_SERVICE"),
            ApiPaths.INFO, OperationalOpenApiConfig::documentInfo,
            ApiPaths.PROMETHEUS, OperationalOpenApiConfig::documentPrometheus);

    /**
     * Health paths springdoc doesn't generate (it lists only {@code /health}), added when {@code /health} is served.
     */
    private static final List<String> HEALTH_GROUPS = List.of(ApiPaths.HEALTH_LIVENESS, ApiPaths.HEALTH_READINESS);

    private static final String METRICS_EXAMPLE = String.join("\n",
            "# HELP process_uptime_seconds The uptime of the Java virtual machine",
            "# TYPE process_uptime_seconds gauge",
            "process_uptime_seconds{application=\"ctam-jomockapi\"} 6.321",
            "# HELP http_server_requests_seconds",
            "# TYPE http_server_requests_seconds summary",
            "http_server_requests_seconds_count{application=\"ctam-jomockapi\",error=\"none\",exception=\"none\","
            + "method=\"GET\",outcome=\"SUCCESS\",status=\"200\",uri=\"/api/v1/reference_data/{attribute_name}\"} 1",
            "");

    @Bean
    public OpenApiCustomizer operationalEndpointsCustomizer() {
        return OperationalOpenApiConfig::customise;
    }

    static void customise(OpenAPI openApi) {
        if (openApi.getPaths() == null) {
            return;
        }
        PathItem health = openApi.getPaths().get(ApiPaths.PLATFORM_HEALTH);
        if (health != null && health.getGet() != null) {
            HEALTH_GROUPS.forEach(path -> openApi.getPaths().addPathItem(path, new PathItem().get(new Operation()
                    .operationId(path.substring(path.lastIndexOf('/') + 1)))));
        }
        boolean documented = false;
        for (Map.Entry<String, Consumer<Operation>> documenter : DOCUMENTERS.entrySet()) {
            PathItem item = openApi.getPaths().get(documenter.getKey());
            if (item != null && item.getGet() != null) {
                Operation operation = item.getGet();
                operation.setTags(new ArrayList<>(List.of(PLATFORM_TAG)));
                operation.setSecurity(null);
                documenter.getValue().accept(operation);
                documented = true;
            }
        }
        if (documented) {
            registerSchemas(openApi, BuildInfoResponse.class);
            registerSchemas(openApi, HealthResponse.class);
        }
        replaceFrameworkTag(openApi, documented);
    }

    private static void documentHealth(Operation operation, String summary, String description, String unavailable) {
        operation.summary(summary).description(description).setParameters(null);
        operation.setResponses(new ApiResponses()
                .addApiResponse("200", new ApiResponse()
                        .description("Available")
                        .content(json(HealthResponse.class.getSimpleName(), example("status", "UP"))))
                .addApiResponse("503", new ApiResponse()
                        .description("Not available")
                        .content(json(HealthResponse.class.getSimpleName(), example("status", unavailable)))));
    }

    private static void documentInfo(Operation operation) {
        operation.summary("Build information")
                .description("The build and git details recorded when the service was built: `build` (name, "
                             + "artifact, group, version and time) and `git` (branch, commit id shortened to 7 "
                             + "characters, and commit time). `git` is absent when the build had no git checkout. "
                             + "No other field appears. Needs no token.");
        Map<String, Object> commit = example("id", "adb8316", "time", "2026-12-14T14:40:14Z");
        Map<String, Object> example = new LinkedHashMap<>();
        example.put("build", example("name", "ctam-jomockapi", "artifact", "ctam-jomockapi",
                                     "group", "uk.gov.hmcts.ctam.jo", "version", "0.0.1",
                                     "time", "2026-12-15T11:06:40.263Z"));
        example.put("git", example("branch", "master", "commit", commit));
        operation.setResponses(new ApiResponses().addApiResponse("200", new ApiResponse()
                .description("Build information")
                .content(json(BuildInfoResponse.class.getSimpleName(), example))));
    }

    private static void documentPrometheus(Operation operation) {
        operation.summary("Prometheus metrics")
                .description("JVM (memory, garbage collection, threads), process (CPU, uptime) and HTTP request "
                             + "metrics (count and duration by method, route template and status) in the Prometheus "
                             + "text format. Every series carries `application=\"ctam-jomockapi\"`; requests are "
                             + "labelled by route template, never by a value the caller sent. Nothing scrapes it yet "
                             + "(016 DF-14). Needs no token.");
        if (operation.getParameters() != null) {
            operation.getParameters().forEach(parameter -> parameter.required(false).description(
                    "includedNames".equals(parameter.getName())
                            ? "Optional. Comma-separated metric names to include; all metrics when absent."
                            : "Optional. An alternative output format, such as OpenMetrics; the Prometheus text "
                              + "format when absent."));
        }
        operation.setResponses(new ApiResponses().addApiResponse("200", new ApiResponse()
                .description("Metrics in the Prometheus text format (version 0.0.4)")
                .content(new Content().addMediaType(TEXT_PLAIN_VALUE, new MediaType()
                        .schema(new StringSchema())
                        .example(METRICS_EXAMPLE)))));
    }

    private static Content json(String schemaName, Object example) {
        return new Content().addMediaType(APPLICATION_JSON_VALUE, new MediaType()
                .schema(new Schema<>().$ref(SCHEMAS + schemaName))
                .example(example));
    }

    /**
     * An example object from alternating keys and values, in order.
     */
    private static Map<String, Object> example(Object... keysAndValues) {
        Map<String, Object> example = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            example.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return example;
    }

    @SuppressWarnings("rawtypes")
    private static void registerSchemas(OpenAPI openApi, Class<?> type) {
        if (openApi.getComponents() == null) {
            openApi.setComponents(new Components());
        }
        Map<String, Schema> schemas = ModelConverters.getInstance(true).readAll(new AnnotatedType(type));
        schemas.forEach(openApi.getComponents()::addSchemas);
    }

    private static void replaceFrameworkTag(OpenAPI openApi, boolean documented) {
        List<Tag> tags = openApi.getTags() == null ? new ArrayList<>() : new ArrayList<>(openApi.getTags());
        tags.removeIf(tag -> FRAMEWORK_TAG.equals(tag.getName()) || PLATFORM_TAG.equals(tag.getName()));
        if (documented) {
            tags.add(new Tag().name(PLATFORM_TAG).description(PLATFORM_TAG_DESCRIPTION));
        }
        openApi.setTags(tags.isEmpty() ? null : tags);
    }
}
