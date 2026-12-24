package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.DELETED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.LEAVERS;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.PEOPLE;
import static uk.gov.hmcts.ctam.jo.testsupport.JsonTrees.parse;
import static uk.gov.hmcts.ctam.jo.testsupport.TestTokens.BEARER_TOKEN;

/**
 * Asserts the generated {@code /v3/api-docs} against 018's contracts/deleted-api.md and the spec's Records section
 * (FR-053, AC-023), and checks actual responses against the document's own schemas, so the document can't drift from
 * what the route returns.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class DeletedOpenApiContractTest {

    /**
     * Each schema's properties in order; every one is required and none is nullable (018 spec § Records).
     */
    private static final Map<String, List<String>> PROPERTIES = Map.of(
            "DeletedApiResponse", List.of("results", "pagination"),
            "DeletedResponse", List.of("personal_code", "deleted", "deleted_on", "last_updated"),
            "PaginationResponse", List.of("results", "pages", "current_page", "results_per_page", "more_pages"));

    @LocalServerPort
    private int port;

    private JsonNode root;

    @BeforeEach
    void fetchApiDocs() {
        root = parse(new TestRestTemplate().getForObject("http://localhost:" + port + "/v3/api-docs", String.class));
    }

    @Test
    void theOperationIsIdentifiedTaggedAndSecured() {
        assertThat(root.path("paths").propertyNames()).contains(DELETED);
        assertThat(root.path("paths").path(DELETED).propertyNames()).containsExactly("get");
        assertThat(search().path("operationId").asString()).isEqualTo("searchDeleted");
        assertThat(search().path("summary").asString()).isEqualTo("Get deleted");
        assertThat(search().path("tags")).hasSize(1);
        assertThat(search().path("tags").get(0).asString()).isEqualTo("People");
        assertThat(search().path("security").get(0).has("bearerAuth")).isTrue();
    }

    @Test
    void thePeopleTagIsDefinedOnceAndSharedWithThePeopleAndLeaversRoutes() {
        List<JsonNode> peopleTags = new ArrayList<>();
        root.path("tags").forEach(tag -> {
            if ("People".equals(tag.path("name").asString())) {
                peopleTags.add(tag);
            }
        });
        assertThat(peopleTags).hasSize(1);
        assertThat(peopleTags.getFirst().path("description").asString())
                .isEqualTo("Synthetic judicial office holders.");
        assertThat(root.path("paths").path(PEOPLE).path("get").path("tags").get(0).asString()).isEqualTo("People");
        assertThat(root.path("paths").path(LEAVERS).path("get").path("tags").get(0).asString()).isEqualTo("People");
    }

    @Test
    void parametersFollowTheContract() {
        JsonNode deletedSince = parameter("deleted_since");
        assertThat(deletedSince.path("in").asString()).isEqualTo("query");
        assertThat(deletedSince.path("required").asBoolean()).isTrue();
        assertThat(deletedSince.path("schema").path("type").asString()).isEqualTo("string");
        assertThat(deletedSince.path("schema").path("format").asString()).isEqualTo("date");

        for (Map.Entry<String, Integer> paging : Map.of("page", 1, "per_page", 50).entrySet()) {
            JsonNode parameter = parameter(paging.getKey());
            assertThat(parameter.path("in").asString()).isEqualTo("query");
            assertThat(parameter.path("required").asBoolean()).isFalse();
            JsonNode schema = parameter.path("schema");
            assertThat(schema.path("type").asString()).isEqualTo("integer");
            assertThat(schema.path("format").asString()).isEqualTo("int64");
            assertThat(schema.path("minimum").asInt()).isEqualTo(1);
            assertThat(schema.path("default").asInt()).isEqualTo(paging.getValue());
        }
        List<String> queryNames = new ArrayList<>();
        search().path("parameters").forEach(parameter -> {
            if ("query".equals(parameter.path("in").asString())) {
                queryNames.add(parameter.path("name").asString());
            }
        });
        assertThat(queryNames).containsExactly("deleted_since", "page", "per_page");
        assertThat(parameter("X-Correlation-Id").path("in").asString()).isEqualTo("header");
    }

    @Test
    void responsesCarryTheCorrelationHeaderAndTheSharedErrors() {
        assertThat(search().path("responses").propertyNames()).containsExactly("200", "400", "401", "406", "500");
        search().path("responses").properties().forEach(response -> {
            assertThat(response.getValue().path("headers").has("X-Correlation-Id")).as(response.getKey()).isTrue();
            assertThat(response.getValue().path("headers").has("WWW-Authenticate"))
                    .as(response.getKey()).isEqualTo("401".equals(response.getKey()));
        });
        assertThat(schemaRef("200")).isEqualTo("DeletedApiResponse");
        for (String error : List.of("400", "401", "406", "500")) {
            assertThat(schemaRef(error)).as(error).isEqualTo("ErrorResponse");
        }
    }

    @Test
    void schemasHaveExactlyTheSpecsPropertiesAllRequiredNoneNullable() {
        PROPERTIES.forEach((name, properties) -> {
            JsonNode schema = schema(name);
            assertThat(schema.path("properties").propertyNames()).as(name).containsExactlyElementsOf(properties);
            assertThat(texts(schema.path("required"))).as(name).containsExactlyInAnyOrderElementsOf(properties);
            properties.forEach(property -> assertThat(isNullable(schema.path("properties").path(property)))
                    .as("%s.%s nullable", name, property).isFalse());
        });
        JsonNode deleted = schema("DeletedResponse").path("properties");
        assertThat(deleted.has("id")).isFalse();
        assertThat(deleted.has("per_id")).isFalse();
        assertThat(deleted.path("personal_code").path("type").asString()).isEqualTo("string");
        assertThat(deleted.path("deleted").path("type").asString()).isEqualTo("boolean");
        assertThat(deleted.path("deleted_on").path("type").asString()).isEqualTo("string");
        assertThat(deleted.path("deleted_on").path("format").asString()).isEqualTo("date");
        assertThat(deleted.path("last_updated").path("type").asString()).isEqualTo("string");
        assertThat(deleted.path("last_updated").path("format").asString()).isEqualTo("date");
        JsonNode response = schema("DeletedApiResponse").path("properties");
        assertThat(response.path("results").path("items").path("$ref").asString())
                .isEqualTo("#/components/schemas/DeletedResponse");
        assertThat(response.path("pagination").path("$ref").asString())
                .isEqualTo("#/components/schemas/PaginationResponse");
    }

    @Test
    void theWholeDatasetMatchesTheDocumentsSchemas() {
        JsonNode body = getJson(DELETED + "?deleted_since=2000-01-01");

        assertThat(body.path("results")).hasSize(40);
        assertMatches(body, "DeletedApiResponse", "$");
    }

    /**
     * Checks a value against a component schema: exactly the schema's properties, all present, and each value of the
     * schema's type and format; follows $ref and items.
     */
    private void assertMatches(JsonNode value, String schemaName, String at) {
        JsonNode schema = schema(schemaName);
        assertThat(value.propertyNames()).as(at)
                .containsExactlyInAnyOrderElementsOf(schema.path("properties").propertyNames());
        value.properties().forEach(entry -> assertValue(entry.getValue(), schema.path("properties")
                .path(entry.getKey()), at + "." + entry.getKey()));
    }

    private void assertValue(JsonNode value, JsonNode propertySchema, String at) {
        if (propertySchema.has("$ref")) {
            assertMatches(value, propertySchema.path("$ref").asString().replace("#/components/schemas/", ""), at);
            return;
        }
        assertThat(value.isNull()).as("%s is null", at).isFalse();
        switch (propertySchema.path("type").asString()) {
            case "array" -> {
                assertThat(value.isArray()).as(at).isTrue();
                for (int index = 0; index < value.size(); index++) {
                    assertValue(value.get(index), propertySchema.path("items"), at + "[" + index + "]");
                }
            }
            case "integer" -> assertThat(value.isIntegralNumber()).as(at).isTrue();
            case "boolean" -> assertThat(value.isBoolean()).as(at).isTrue();
            case "string" -> {
                assertThat(value.isString()).as(at).isTrue();
                String format = propertySchema.path("format").asString();
                if ("date".equals(format)) {
                    assertThat(value.asString()).as(at).matches("^[0-9]{4}-[0-9]{2}-[0-9]{2}$");
                } else if ("uuid".equals(format)) {
                    assertThat(value.asString()).as(at)
                            .matches("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
                }
            }
            default -> throw new AssertionError(at + ": unexpected schema " + propertySchema);
        }
    }

    /**
     * OpenAPI 3.1 writes a nullable type as {@code ["string", "null"]}; 3.0 as {@code nullable: true}.
     */
    private static boolean isNullable(JsonNode propertySchema) {
        JsonNode type = propertySchema.path("type");
        return propertySchema.path("nullable").asBoolean(false) || type.isArray() && texts(type).contains("null");
    }

    private JsonNode getJson(String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, BEARER_TOKEN);
        return parse(new TestRestTemplate().exchange(URI.create("http://localhost:" + port + path), HttpMethod.GET,
                                                     new HttpEntity<>(headers), String.class).getBody());
    }

    private JsonNode search() {
        return root.path("paths").path(DELETED).path("get");
    }

    private String schemaRef(String status) {
        return search().path("responses").path(status).path("content").path("application/json").path("schema")
                .path("$ref").asString().replace("#/components/schemas/", "");
    }

    private JsonNode schema(String name) {
        JsonNode schema = root.path("components").path("schemas").path(name);
        assertThat(schema.isMissingNode()).as("schema %s", name).isFalse();
        return schema;
    }

    private JsonNode parameter(String name) {
        for (JsonNode parameter : search().path("parameters")) {
            if (name.equals(parameter.path("name").asString())) {
                return parameter;
            }
        }
        throw new AssertionError("no parameter " + name);
    }

    private static Set<String> texts(JsonNode array) {
        List<String> texts = new ArrayList<>();
        array.forEach(item -> texts.add(item.asString()));
        return Set.copyOf(texts);
    }
}
