package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.ctam.jo.testsupport.LeaversHttp;
import uk.gov.hmcts.ctam.jo.testsupport.TestTarget;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.LEFT_SINCE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.METHOD_NOT_ALLOWED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.NOT_ACCEPTABLE;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.PERSON_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.RESOURCE_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.PEOPLE;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversHttp.BEFORE_EVERY_RECORD;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversHttp.DATASET_SIZE;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversHttp.LEAVER_FIELDS;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversHttp.MID_DATE;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversHttp.idsInOrder;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.assertError;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.assertUnauthorized;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.golden;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.json;

/**
 * 017's acceptance scenarios, end to end over real HTTP against the default datasets. Test names start with the
 * scenario they cover.
 *
 * <p>Restarts (AC-004, SC-003): every test run starts a new JVM and a new application, and the golden files are fixed
 * bytes, so a response that changed across restarts or calendar days would fail them, as in 013.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class LeaversFunctionalTest {

    private static final String DEFAULT_SEARCH = "?left_since=" + BEFORE_EVERY_RECORD;

    private static final String WHOLE_DATASET = DEFAULT_SEARCH + "&per_page=" + DATASET_SIZE;

    private static final String CORRELATION_ID = "X-Correlation-Id";

    @LocalServerPort
    private int port;

    private final LeaversHttp http = new LeaversHttp(() -> port);

    // US1: search by left_since.

    @Test
    void ac001BeforeEveryRecordReturnsTheFirstFiftyOfAll() {
        JsonNode body = http.ok(DEFAULT_SEARCH);

        assertThat(body.propertyNames()).containsExactly("results", "pagination");
        assertThat(body.get("results")).hasSize(50);
        assertThat(body.get("pagination").get("results").asLong()).isEqualTo(DATASET_SIZE);
    }

    @Test
    void ac002AMidRangeDateReturnsExactlyTheLeaversWhoLeftOnOrAfterIt() {
        List<String> expected = idsInOrder(http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE).stream()
                .filter(leaver -> !leftOn(leaver).isBefore(LocalDate.parse(MID_DATE))).toList());

        JsonNode body = http.ok("?left_since=" + MID_DATE + "&per_page=" + DATASET_SIZE);

        assertThat(expected).hasSize(30);
        assertThat(body.get("pagination").get("results").asLong()).isEqualTo(expected.size());
        assertThat(idsInOrder(body.get("results"))).isEqualTo(expected);
    }

    @Test
    void ac003ADateAfterEveryLeftOnReturnsNothing() {
        JsonNode body = http.ok("?left_since=2999-01-01");

        assertThat(body.get("results")).isEmpty();
        JsonNode pagination = body.get("pagination");
        assertThat(pagination.get("results").asLong()).isZero();
        assertThat(pagination.get("pages").asLong()).isZero();
        assertThat(pagination.get("more_pages").asBoolean()).isFalse();
    }

    @Test
    void ac004AndSc003OneHundredRepeatedCallsAreIdenticalAndOrderedByLeftOnThenId() {
        String first = http.get(WHOLE_DATASET).getBody();
        for (int call = 1; call < 100; call++) {
            assertThat(http.get(WHOLE_DATASET).getBody()).as("call %d", call + 1).isEqualTo(first);
        }
        List<String> keys = new ArrayList<>();
        json(http.get(WHOLE_DATASET)).get("results")
                .forEach(leaver -> keys.add(leaver.get("left_on").asString() + " " + leaver.get("id").asString()));
        assertThat(keys).hasSize(DATASET_SIZE).isSorted();
    }

    @Test
    void ac005EveryLeaverHasExactlyTheSixFieldsWithTheirTypes() {
        for (JsonNode leaver : http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE)) {
            String id = leaver.get("id").asString();
            assertThat(leaver.propertyNames()).as(id).containsExactlyElementsOf(LEAVER_FIELDS);
            assertThat(id).matches("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
            assertThat(leaver.get("per_id").isIntegralNumber()).as(id).isTrue();
            assertThat(leaver.get("personal_code").isString()).as(id).isTrue();
            assertThat(leaver.get("personal_code").asString()).as(id).matches("^[0-9]+$");
            assertThat(leaver.get("leaver").isBoolean() && leaver.get("leaver").asBoolean()).as(id).isTrue();
            assertThat(leaver.get("left_on").asString()).as(id).matches("^\\d{4}-\\d{2}-\\d{2}$");
            assertThat(leaver.get("last_updated").asString()).as(id).matches("^\\d{4}-\\d{2}-\\d{2}$");
            assertThat(LocalDate.parse(leaver.get("last_updated").asString())).as(id).isAfterOrEqualTo(leftOn(leaver));
        }
    }

    @Test
    void ec001ALeaversOwnLeftOnIncludesThem() {
        JsonNode someone = http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE).get(40);

        JsonNode body = http.ok("?left_since=" + someone.get("left_on").asString() + "&per_page=" + DATASET_SIZE);

        assertThat(idsInOrder(body.get("results"))).contains(someone.get("id").asString());
    }

    @Test
    void ec002LeaversSharingALeftOnAreOrderedById() {
        Map<String, List<String>> idsByDate = new TreeMap<>();
        http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE).forEach(leaver -> idsByDate
                .computeIfAbsent(leaver.get("left_on").asString(), date -> new ArrayList<>())
                .add(leaver.get("id").asString()));

        List<List<String>> ties = idsByDate.values().stream().filter(ids -> ids.size() > 1).toList();
        assertThat(ties).isNotEmpty().allSatisfy(ids -> assertThat(ids).isSorted());
    }

    @Test
    void defaultSearchMatchesItsGoldenFile() throws IOException {
        assertThat(http.get(DEFAULT_SEARCH).getBody()).isEqualTo(golden("leavers_default_page1.json"));
    }

    // US2: paging.

    @Test
    void ac006DefaultsAreTheFirstPageOfFifty() {
        JsonNode pagination = http.ok(DEFAULT_SEARCH).get("pagination");

        assertThat(pagination.get("current_page").asLong()).isEqualTo(1);
        assertThat(pagination.get("results_per_page").asLong()).isEqualTo(50);
        assertThat(pagination.get("pages").asLong()).isEqualTo(2);
        assertThat(pagination.get("more_pages").asBoolean()).isTrue();
        assertThat(http.ok(DEFAULT_SEARCH + "&page=2").get("results")).hasSize(10);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 7, 50, DATASET_SIZE})
    void ac007AndSc002WalkingEveryPageReturnsEachLeaverOnceInOrder(int perPage) {
        List<String> expected = idsInOrder(json(http.get(WHOLE_DATASET)).get("results"));
        long pages = (DATASET_SIZE + perPage - 1) / perPage;
        List<String> walked = new ArrayList<>();

        for (long page = 1; page <= pages; page++) {
            JsonNode body = http.ok(DEFAULT_SEARCH + "&per_page=" + perPage + "&page=" + page);
            JsonNode pagination = body.get("pagination");
            assertThat(pagination.get("pages").asLong()).isEqualTo(pages);
            assertThat(pagination.get("results").asLong()).isEqualTo(DATASET_SIZE);
            assertThat(pagination.get("current_page").asLong()).isEqualTo(page);
            assertThat(pagination.get("results_per_page").asLong()).isEqualTo(perPage);
            assertThat(pagination.get("more_pages").asBoolean()).isEqualTo(page < pages);
            assertThat(body.get("results").size())
                    .isEqualTo(page < pages ? perPage : DATASET_SIZE - (pages - 1) * perPage);
            walked.addAll(idsInOrder(body.get("results")));
        }

        assertThat(walked).hasSize(DATASET_SIZE).doesNotHaveDuplicates().isEqualTo(expected);
    }

    @Test
    void ac008APagePastTheLastIsEmpty() {
        JsonNode body = http.ok(DEFAULT_SEARCH + "&page=3");

        assertThat(body.get("results")).isEmpty();
        JsonNode pagination = body.get("pagination");
        assertThat(pagination.get("current_page").asLong()).isEqualTo(3);
        assertThat(pagination.get("results").asLong()).isEqualTo(DATASET_SIZE);
        assertThat(pagination.get("pages").asLong()).isEqualTo(2);
        assertThat(pagination.get("results_per_page").asLong()).isEqualTo(50);
        assertThat(pagination.get("more_pages").asBoolean()).isFalse();
    }

    @Test
    void ac009APageSizeLargerThanTheMatchesPutsEveryoneOnPageOne() {
        JsonNode body = http.ok(DEFAULT_SEARCH + "&per_page=500");

        assertThat(body.get("results")).hasSize(DATASET_SIZE);
        assertThat(body.get("pagination").get("pages").asLong()).isEqualTo(1);
        assertThat(body.get("pagination").get("more_pages").asBoolean()).isFalse();
    }

    @Test
    void ec003TheLargestPageAndPageSizeAreAccepted() {
        JsonNode farPage = http.ok(DEFAULT_SEARCH + "&page=9223372036854775807");
        assertThat(farPage.get("results")).isEmpty();
        assertThat(farPage.get("pagination").get("current_page").asLong()).isEqualTo(Long.MAX_VALUE);

        JsonNode hugePage = http.ok(DEFAULT_SEARCH + "&per_page=9223372036854775807");
        assertThat(hugePage.get("results")).hasSize(DATASET_SIZE);
        assertThat(hugePage.get("pagination").get("pages").asLong()).isEqualTo(1);
    }

    @Test
    void ec004LeadingZerosAreAllowed() {
        assertThat(http.get(DEFAULT_SEARCH + "&page=007").getBody())
                .isEqualTo(http.get(DEFAULT_SEARCH + "&page=7").getBody());
    }

    @Test
    void wholeDatasetMatchesItsGoldenFile() throws IOException {
        assertThat(http.get(WHOLE_DATASET).getBody()).isEqualTo(golden("leavers_all.json"));
    }

    // US3: leavers are not office holders.

    @Test
    void ac010AndSc004NoLeaverSharesAnIdentifierWithAnOfficeHolder() {
        List<JsonNode> leavers = http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE);
        JsonNode officeHolders = json(http.getPath(PEOPLE + "?updated_since=" + BEFORE_EVERY_RECORD + "&per_page=500"))
                .get("results");
        assertThat(officeHolders).hasSize(120);

        for (String field : List.of("id", "per_id", "personal_code")) {
            Set<String> held = new HashSet<>();
            officeHolders.forEach(holder -> held.add(holder.get(field).asString()));
            assertThat(held).as(field).hasSize(120).doesNotContain("");
            assertThat(leavers).as(field).noneMatch(leaver -> held.contains(leaver.get(field).asString()));
        }
    }

    @Test
    void ac011NoLeaverIsFoundOnThePeopleRoutes() {
        List<String> leaverIds = idsInOrder(http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE));

        for (String id : leaverIds) {
            assertError(http.getPath(PEOPLE + "/" + id), 404, PERSON_NOT_FOUND);
        }
        List<String> officeHolderIds = idsInOrder(
                json(http.getPath(PEOPLE + "?updated_since=" + BEFORE_EVERY_RECORD + "&per_page=500")).get("results"));
        assertThat(officeHolderIds).doesNotContainAnyElementsOf(leaverIds);
    }

    // US5: credentials.

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {"null", "Bearer wrong", "Basic dXNlcjpwYXNz"})
    void ac017RequestsWithoutAValidTokenAreRefused(String authorization) {
        ResponseEntity<String> response = http.send(HttpMethod.GET, DEFAULT_SEARCH, authorization);

        assertUnauthorized(response);
        assertThat(json(response).has("pagination")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?left_since=", DEFAULT_SEARCH + "&foo=1", DEFAULT_SEARCH + "&page=0",
        DEFAULT_SEARCH + "&page=1&page=2"})
    void ac018AuthenticationIsCheckedFirst(String suffix) {
        assertUnauthorized(http.send(HttpMethod.GET, suffix, "Bearer wrong"));
        assertUnauthorized(http.send(HttpMethod.GET, suffix, null));
    }

    // US4: invalid requests ({s} is the search with a valid left_since).

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        '' | left_since is required.
        ?left_since= | left_since is required.
        ?left_since=yesterday | left_since must be a valid date.
        ?left_since=2025-06-01T00:00:00Z | left_since must be a valid date.
        ?left_since=2025-02-30 | left_since must be a valid date.
        {s}&page=0 | page must be a positive whole number.
        {s}&page=-1 | page must be a positive whole number.
        {s}&page=1.5 | page must be a positive whole number.
        {s}&page=abc | page must be a positive whole number.
        {s}&page= | page must be a positive whole number.
        {s}&page=9223372036854775808 | page must be a positive whole number.
        {s}&per_page=0 | per_page must be a positive whole number.
        {s}&per_page=abc | per_page must be a positive whole number.
        {s}&per_page= | per_page must be a positive whole number.
        {s}&per_page=9223372036854775808 | per_page must be a positive whole number.
        {s}&foo=1 | Unsupported query parameter.
        {s}&updated_since=2000-01-01 | Unsupported query parameter.
        {s}&include_previous_appointments=true | Unsupported query parameter.
        {s}&page=1&page=2 | Query parameters must not be repeated.
        """)
    void ac012ToAc014InvalidRequestsAre400WithTheirFixedMessage(String abbreviated, String message) {
        String suffix = abbreviated.replace("{s}", DEFAULT_SEARCH);
        JsonNode body = assertError(http.get(suffix), 400, message);

        assertThat(body.has("results")).isFalse();
        String value = suffix.substring(suffix.lastIndexOf('=') + 1);
        if (value.length() > 3) {
            assertThat(body.get("error").asString()).doesNotContain(value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/x", "/x" + DEFAULT_SEARCH})
    void ac015TrailingSlashesAndExtraSegmentsAreNotFound(String suffix) {
        assertError(http.get(suffix), 404, RESOURCE_NOT_FOUND);
    }

    @Test
    void ac016OtherMethodsAre405AndUnacceptableMediaTypes406() {
        ResponseEntity<String> post = http.send(HttpMethod.POST, DEFAULT_SEARCH, TestTarget.bearerToken());
        assertError(post, 405, METHOD_NOT_ALLOWED);
        assertThat(post.getHeaders().getFirst(HttpHeaders.ALLOW)).isEqualTo("GET");

        assertError(http.getAccepting(DEFAULT_SEARCH, "text/plain"), 406, NOT_ACCEPTABLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?left_since=yesterday", DEFAULT_SEARCH + "&foo=1"})
    void ec009AnUnacceptableMediaTypeIs406BeforeAnyParameterIsChecked(String suffix) {
        assertError(http.getAccepting(suffix, "text/plain"), 406, NOT_ACCEPTABLE);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        ?left_since=bad&page=0&per_page=0 | left_since must be a valid date.
        {s}&page=0&per_page=0 | page must be a positive whole number.
        ?left_since=bad&foo=1 | Unsupported query parameter.
        ?left_since=bad&page=1&page=2 | Query parameters must not be repeated.
        """)
    void ec009TheFirstFailingCheckDecidesTheResponse(String abbreviated, String message) {
        assertError(http.get(abbreviated.replace("{s}", DEFAULT_SEARCH)), 400, message);
    }

    @Test
    void fr004ACallersCorrelationIdIsEchoedOnErrorsAndEqualsTheTraceId() {
        ResponseEntity<String> response = http.getWithHeader("?left_since=bad", CORRELATION_ID, "leavers-check-2");

        JsonNode body = assertError(response, 400, LEFT_SINCE_INVALID);
        assertThat(response.getHeaders().getFirst(CORRELATION_ID)).isEqualTo("leavers-check-2");
        assertThat(body.get("traceId").asString()).isEqualTo("leavers-check-2");
    }

    @Test
    void fr004ACallersCorrelationIdIsEchoedAndOneIsGeneratedOtherwise() {
        ResponseEntity<String> echoed = http.getWithHeader(DEFAULT_SEARCH, CORRELATION_ID, "leavers-check-1");
        assertThat(echoed.getStatusCode().value()).isEqualTo(200);
        assertThat(echoed.getHeaders().getFirst(CORRELATION_ID)).isEqualTo("leavers-check-1");

        String generated = http.get(DEFAULT_SEARCH).getHeaders().getFirst(CORRELATION_ID);
        assertThat(generated).isNotBlank();
    }

    private static LocalDate leftOn(JsonNode leaver) {
        return LocalDate.parse(leaver.get("left_on").asString());
    }
}
