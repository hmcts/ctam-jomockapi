package uk.gov.hmcts.ctam.jo.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.tags.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The operational customiser on hand-built documents, including shapes springdoc doesn't produce (no paths, no
 * GET operation, no operational paths at all). The generated document is checked by OperationalOpenApiContractTest.
 */
class OperationalOpenApiConfigTest {

    @Test
    void documentWithoutPathsIsLeftAlone() {
        OpenAPI openApi = new OpenAPI();

        new OperationalOpenApiConfig().operationalEndpointsCustomizer().customise(openApi);

        assertThat(openApi.getPaths()).isNull();
        assertThat(openApi.getTags()).isNull();
    }

    @Test
    void documentWithoutOperationalPathsGetsNoPlatformTagAndLosesTheFrameworkTag() {
        OpenAPI openApi = new OpenAPI()
                .paths(new Paths().addPathItem(ApiPaths.HEALTHCHECK, new PathItem().get(new Operation())))
                .tags(new ArrayList<>(List.of(new Tag().name(OperationalOpenApiConfig.FRAMEWORK_TAG))));

        OperationalOpenApiConfig.customise(openApi);

        assertThat(openApi.getTags()).isNull();
        assertThat(openApi.getComponents()).isNull();
    }

    @Test
    void operationalPathWithoutGetIsLeftAlone() {
        Operation post = new Operation();
        OpenAPI openApi = new OpenAPI().paths(new Paths().addPathItem(ApiPaths.INFO, new PathItem().post(post)));

        OperationalOpenApiConfig.customise(openApi);

        assertThat(post.getTags()).isNull();
        assertThat(openApi.getTags()).isNull();
    }

    @Test
    void operationalGetIsTaggedPlatformWithNoSecurityAndOtherTagsAreKept() {
        Operation get = new Operation().tags(new ArrayList<>(List.of(OperationalOpenApiConfig.FRAMEWORK_TAG)))
                .security(new ArrayList<>(List.of(new SecurityRequirement().addList(OpenApiConfig.BEARER_AUTH))));
        OpenAPI openApi = new OpenAPI()
                .paths(new Paths().addPathItem(ApiPaths.INFO, new PathItem().get(get)))
                .tags(new ArrayList<>(List.of(new Tag().name("People"),
                                              new Tag().name(OperationalOpenApiConfig.FRAMEWORK_TAG))));

        OperationalOpenApiConfig.customise(openApi);

        assertThat(get.getTags()).containsExactly(OperationalOpenApiConfig.PLATFORM_TAG);
        assertThat(get.getSecurity()).isNull();
        assertThat(openApi.getTags()).extracting(Tag::getName)
                .containsExactly("People", OperationalOpenApiConfig.PLATFORM_TAG);
        assertThat(openApi.getComponents().getSchemas()).containsKey("BuildInfoResponse");
    }

    @Test
    void prometheusParametersAreDescribedAsOptionalAndAMissingListIsAllowed() {
        Operation withParameters = new Operation()
                .addParametersItem(new QueryParameter().name("includedNames").required(true))
                .addParametersItem(new QueryParameter().name("format"));
        Operation withoutParameters = new Operation();

        OperationalOpenApiConfig.customise(new OpenAPI().paths(
                new Paths().addPathItem(ApiPaths.PROMETHEUS, new PathItem().get(withParameters))));
        OperationalOpenApiConfig.customise(new OpenAPI().paths(
                new Paths().addPathItem(ApiPaths.PROMETHEUS, new PathItem().get(withoutParameters))));

        assertThat(withParameters.getParameters()).allSatisfy(parameter -> {
            assertThat(parameter.getRequired()).isFalse();
            assertThat(parameter.getDescription()).startsWith("Optional.");
        });
        assertThat(withParameters.getParameters().get(0).getDescription()).contains("metric names");
        assertThat(withParameters.getParameters().get(1).getDescription()).contains("format");
        assertThat(withoutParameters.getParameters()).isNull();
        assertThat(withoutParameters.getResponses().get("200").getContent()).containsOnlyKeys("text/plain");
    }

    @Test
    void livenessAndReadinessAreAddedOnlyWhenHealthIsServed() {
        OpenAPI served = new OpenAPI().paths(
                new Paths().addPathItem(ApiPaths.PLATFORM_HEALTH, new PathItem().get(new Operation())));
        OpenAPI notServed = new OpenAPI().paths(
                new Paths().addPathItem(ApiPaths.PLATFORM_HEALTH, new PathItem().post(new Operation())));

        OperationalOpenApiConfig.customise(served);
        OperationalOpenApiConfig.customise(notServed);

        assertThat(served.getPaths()).containsKeys(ApiPaths.HEALTH_LIVENESS, ApiPaths.HEALTH_READINESS);
        assertThat(served.getPaths().get(ApiPaths.HEALTH_READINESS).getGet().getResponses())
                .containsOnlyKeys("200", "503");
        assertThat(served.getComponents().getSchemas()).containsKey("HealthResponse");
        assertThat(notServed.getPaths()).containsOnlyKeys(ApiPaths.PLATFORM_HEALTH);
    }
}
