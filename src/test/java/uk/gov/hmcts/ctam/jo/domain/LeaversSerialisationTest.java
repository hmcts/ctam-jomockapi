package uk.gov.hmcts.ctam.jo.domain;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.ctam.jo.testsupport.JsonTrees;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The leavers response models write exactly the contract's fields, in the Swagger's order and with their JSON types
 * (017 spec § Records, FR-021).
 */
class LeaversSerialisationTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final LeaverResponse LEAVER = new LeaverResponse("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", 800001L,
            "8100001", true, LocalDate.parse("2019-02-11"), LocalDate.parse("2019-03-01"));

    private static JsonNode write(Object value) {
        return JsonTrees.parse(MAPPER.writeValueAsString(value));
    }

    @Test
    void anyLeaverWritesSixFieldsInOrderWithTheirTypes() {
        JsonNode leaver = write(LEAVER);

        assertThat(leaver.propertyNames())
                .containsExactly("id", "per_id", "personal_code", "leaver", "left_on", "last_updated");
        assertThat(leaver.get("id").isString()).isTrue();
        assertThat(leaver.get("per_id").isIntegralNumber()).isTrue();
        assertThat(leaver.get("per_id").asLong()).isEqualTo(800001L);
        assertThat(leaver.get("personal_code").isString()).isTrue();
        assertThat(leaver.get("leaver").isBoolean()).isTrue();
        assertThat(leaver.get("leaver").asBoolean()).isTrue();
        assertThat(leaver.get("left_on").asString()).isEqualTo("2019-02-11");
        assertThat(leaver.get("last_updated").asString()).isEqualTo("2019-03-01");
        assertThat(leaver.properties()).noneMatch(entry -> entry.getValue().isNull());
    }

    @Test
    void theSearchResponseWritesResultsThenPagination() {
        JsonNode response = write(new LeaverApiResponse(List.of(LEAVER), new PaginationResponse(1, 1, 1, 50, false)));

        assertThat(response.propertyNames()).containsExactly("results", "pagination");
        assertThat(response.get("pagination").propertyNames())
                .containsExactly("results", "pages", "current_page", "results_per_page", "more_pages");
    }
}
