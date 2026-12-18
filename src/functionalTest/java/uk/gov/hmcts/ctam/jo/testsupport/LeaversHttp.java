package uk.gov.hmcts.ctam.jo.testsupport;

import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.LEAVERS;

/**
 * Real-HTTP calls and the field list of 017's Records section, shared by the leavers functional tests. Raw requests go
 * through {@link ReferenceDataHttp}, which is route-neutral.
 */
public final class LeaversHttp {

    /**
     * Every {@code LeaverResponse} field, in the Swagger's order.
     */
    public static final List<String> LEAVER_FIELDS =
            List.of("id", "per_id", "personal_code", "leaver", "left_on", "last_updated");

    /**
     * The size of the default dataset (FR-031).
     */
    public static final int DATASET_SIZE = 60;

    /**
     * A date before every leaver left.
     */
    public static final String BEFORE_EVERY_RECORD = "2000-01-01";

    /**
     * A left_on inside the default dataset; Postman's {@code leaversMidDate}. 30 leavers left on or after it.
     */
    public static final String MID_DATE = "2022-09-08";

    private final ReferenceDataHttp http;

    public LeaversHttp(IntSupplier port) {
        this.http = new ReferenceDataHttp(port);
    }

    /**
     * An authorised GET of {@code /api/v1/leavers} plus {@code suffix}, sent exactly as given.
     */
    public ResponseEntity<String> get(String suffix) {
        return http.get(LEAVERS + suffix);
    }

    public ResponseEntity<String> getAccepting(String suffix, String accept) {
        return http.getAccepting(LEAVERS + suffix, accept);
    }

    public ResponseEntity<String> getWithHeader(String suffix, String name, String value) {
        return http.getWithHeader(LEAVERS + suffix, name, value);
    }

    /**
     * A request with the given Authorization header, or none when it is null.
     */
    public ResponseEntity<String> send(HttpMethod method, String suffix, String authorization) {
        return http.send(method, LEAVERS + suffix, authorization);
    }

    /**
     * An authorised GET of any path, such as a People route.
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
     * Every leaver a search matches, by walking every page.
     */
    public List<JsonNode> searchAll(String leftSince, long perPage) {
        List<JsonNode> all = new ArrayList<>();
        long page = 1;
        boolean more = true;
        while (more) {
            JsonNode body = ok("?left_since=" + leftSince + "&per_page=" + perPage + "&page=" + page);
            body.get("results").forEach(all::add);
            more = body.get("pagination").get("more_pages").asBoolean();
            page++;
        }
        return all;
    }

    /**
     * The ids of a JSON array of records, or of a list of them, in order.
     */
    public static List<String> idsInOrder(Iterable<JsonNode> records) {
        List<String> ids = new ArrayList<>();
        records.forEach(record -> ids.add(record.get("id").asString()));
        return ids;
    }
}
