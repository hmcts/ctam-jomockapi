package uk.gov.hmcts.ctam.jo.domain;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.ctam.jo.testsupport.JsonTrees;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The deleted-records response models write exactly the contract's fields, in the Swagger's order and with their JSON
 * types (018 spec § Records, FR-021).
 */
class DeletedSerialisationTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final DeletedResponse RECORD =
            new DeletedResponse("7100001", true, LocalDate.parse("2019-02-11"), LocalDate.parse("2019-03-01"));

    private static JsonNode write(Object value) {
        return JsonTrees.parse(MAPPER.writeValueAsString(value));
    }

    @Test
    void anyRecordWritesFourFieldsInOrderWithTheirTypes() {
        JsonNode record = write(RECORD);

        assertThat(record.propertyNames()).containsExactly("personal_code", "deleted", "deleted_on", "last_updated");
        assertThat(record.has("id")).isFalse();
        assertThat(record.has("per_id")).isFalse();
        assertThat(record.get("personal_code").isString()).isTrue();
        assertThat(record.get("personal_code").asString()).isEqualTo("7100001");
        assertThat(record.get("deleted").isBoolean()).isTrue();
        assertThat(record.get("deleted").asBoolean()).isTrue();
        assertThat(record.get("deleted_on").asString()).isEqualTo("2019-02-11");
        assertThat(record.get("last_updated").asString()).isEqualTo("2019-03-01");
        assertThat(record.properties()).noneMatch(entry -> entry.getValue().isNull());
    }

    @Test
    void theSearchResponseWritesResultsThenPagination() {
        JsonNode response = write(new DeletedApiResponse(List.of(RECORD), new PaginationResponse(1, 1, 1, 50, false)));

        assertThat(response.propertyNames()).containsExactly("results", "pagination");
        assertThat(response.get("pagination").propertyNames())
                .containsExactly("results", "pages", "current_page", "results_per_page", "more_pages");
    }
}
