package uk.gov.hmcts.ctam.jo.testsupport;

import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.DELETED;

/**
 * Real-HTTP calls and the field list of 018's Records section, shared by the deleted-records functional tests. Raw
 * requests go through {@link ReferenceDataHttp}, which is route-neutral.
 */
public final class DeletedHttp {

    /**
     * Every {@code DeletedResponse} field, in the Swagger's order.
     */
    public static final List<String> DELETED_FIELDS = List.of("personal_code", "deleted", "deleted_on", "last_updated");

    /**
     * The size of the default dataset (FR-031).
     */
    public static final int DATASET_SIZE = 40;

    /**
     * A date before every record was deleted.
     */
    public static final String BEFORE_EVERY_RECORD = "2000-01-01";

    /**
     * A deleted_on inside the default dataset; Postman's {@code deletedMidDate} must hold the same value (018 tasks
     * T007, T037). Exactly 20 records were deleted on or after it, and 20 before.
     */
    public static final String MID_DATE = "2022-08-17";

    private final ReferenceDataHttp http;

    public DeletedHttp(IntSupplier port) {
        this.http = new ReferenceDataHttp(port);
    }

    /**
     * An authorised GET of {@code /api/v1/deleted} plus {@code suffix}, sent exactly as given.
     */
    public ResponseEntity<String> get(String suffix) {
        return http.get(DELETED + suffix);
    }

    public ResponseEntity<String> getAccepting(String suffix, String accept) {
        return http.getAccepting(DELETED + suffix, accept);
    }

    public ResponseEntity<String> getWithHeader(String suffix, String name, String value) {
        return http.getWithHeader(DELETED + suffix, name, value);
    }

    /**
     * A request with the given Authorization header, or none when it is null.
     */
    public ResponseEntity<String> send(HttpMethod method, String suffix, String authorization) {
        return http.send(method, DELETED + suffix, authorization);
    }

    /**
     * An authorised GET of any path, such as a People or leavers route.
     */
    public ResponseEntity<String> getPath(String path) {
        return http.get(path);
    }

    /**
     * An authorised GET that must return {@code 200}, parsed.
     */
    public JsonNode ok(String suffix) {
        ResponseEntity<String> response = get(suffix);
        assertThat(response.getStatusCode().value()).as(suffix).isEqualTo(200);
        assertThat(response.getHeaders().getContentType()).hasToString("application/json");
        return ReferenceDataHttp.json(response);
    }

    /**
     * Every record a search matches, by walking every page.
     */
    public List<JsonNode> searchAll(String deletedSince, long perPage) {
        List<JsonNode> all = new ArrayList<>();
        long page = 1;
        boolean more = true;
        while (more) {
            JsonNode body = ok("?deleted_since=" + deletedSince + "&per_page=" + perPage + "&page=" + page);
            body.get("results").forEach(all::add);
            more = body.get("pagination").get("more_pages").asBoolean();
            page++;
        }
        return all;
    }

    /**
     * Every record of an authorised paginated search on any path, such as the People or leavers search, by walking
     * every page; {@code query} is the search's date parameter and value, such as {@code updated_since=2000-01-01}.
     */
    public List<JsonNode> walk(String path, String query, long perPage) {
        List<JsonNode> all = new ArrayList<>();
        long page = 1;
        boolean more = true;
        while (more) {
            ResponseEntity<String> response = getPath(path + "?" + query + "&per_page=" + perPage + "&page=" + page);
            assertThat(response.getStatusCode().value()).as(path).isEqualTo(200);
            JsonNode body = ReferenceDataHttp.json(response);
            body.get("results").forEach(all::add);
            more = body.get("pagination").get("more_pages").asBoolean();
            page++;
        }
        return all;
    }

    /**
     * The personal codes of a JSON array of records, or of a list of them, in order.
     */
    public static List<String> codesInOrder(Iterable<JsonNode> records) {
        List<String> codes = new ArrayList<>();
        records.forEach(record -> codes.add(record.get("personal_code").asString()));
        return codes;
    }
}
