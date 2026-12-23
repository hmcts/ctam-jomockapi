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
import uk.gov.hmcts.ctam.jo.testsupport.DeletedHttp;
import uk.gov.hmcts.ctam.jo.testsupport.TestTarget;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.DELETED_SINCE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.METHOD_NOT_ALLOWED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.NOT_ACCEPTABLE;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.RESOURCE_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.LEAVERS;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.PEOPLE;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedHttp.BEFORE_EVERY_RECORD;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedHttp.DATASET_SIZE;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedHttp.DELETED_FIELDS;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedHttp.MID_DATE;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedHttp.codesInOrder;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.assertError;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.assertUnauthorized;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.golden;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.json;

/**
 * 018's acceptance scenarios, end to end over real HTTP against the default datasets. Test names start with the
 * scenario they cover.
 *
 * <p>Restarts (AC-004, SC-003): every test run starts a new JVM and a new application, and the golden files are fixed
 * bytes, so a response that changed across restarts or calendar days would fail them, as in 013 and 017.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class DeletedFunctionalTest {

    private static final String DEFAULT_SEARCH = "?deleted_since=" + BEFORE_EVERY_RECORD;

    private static final String CORRELATION_ID = "X-Correlation-Id";

    @LocalServerPort
    private int port;

    private final DeletedHttp http = new DeletedHttp(() -> port);

    // US1: search by deleted_since.

    @Test
    void ac001BeforeEveryRecordReturnsTheWholeDatasetOnOnePage() {
        JsonNode body = http.ok(DEFAULT_SEARCH);

        assertThat(body.propertyNames()).containsExactly("results", "pagination");
        assertThat(body.get("results")).hasSize(DATASET_SIZE);
        assertThat(body.get("pagination").get("results").asLong()).isEqualTo(DATASET_SIZE);
    }

    @Test
    void ac002TheMidDateReturnsExactlyTheTwentyRecordsDeletedOnOrAfterIt() {
        List<String> expected = codesInOrder(http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE).stream()
                .filter(record -> !deletedOn(record).isBefore(LocalDate.parse(MID_DATE))).toList());

        JsonNode body = http.ok("?deleted_since=" + MID_DATE);

        assertThat(expected).hasSize(20);
        assertThat(body.get("pagination").get("results").asLong()).isEqualTo(20);
        assertThat(codesInOrder(body.get("results"))).isEqualTo(expected);
        body.get("results").forEach(record -> assertThat(deletedOn(record))
                .isAfterOrEqualTo(LocalDate.parse(MID_DATE)));
    }

    @Test
    void ac003ADateAfterEveryDeletedOnReturnsNothing() {
        JsonNode body = http.ok("?deleted_since=2999-01-01");

        assertThat(body.get("results")).isEmpty();
        JsonNode pagination = body.get("pagination");
        assertThat(pagination.get("results").asLong()).isZero();
        assertThat(pagination.get("pages").asLong()).isZero();
        assertThat(pagination.get("more_pages").asBoolean()).isFalse();
    }

    @Test
    void ac004AndSc003OneHundredRepeatedCallsAreIdenticalAndOrderedByDeletedOnThenPersonalCode() {
        String first = http.get(DEFAULT_SEARCH).getBody();
        for (int call = 1; call < 100; call++) {
            assertThat(http.get(DEFAULT_SEARCH).getBody()).as("call %d", call + 1).isEqualTo(first);
        }
        List<String> keys = new ArrayList<>();
        json(http.get(DEFAULT_SEARCH)).get("results").forEach(record -> keys.add(
                record.get("deleted_on").asString() + " " + record.get("personal_code").asString()));
        assertThat(keys).hasSize(DATASET_SIZE).isSorted();
    }

    @Test
    void ac005EveryRecordHasExactlyTheFourFieldsWithTheirTypes() {
        for (JsonNode record : http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE)) {
            String code = record.get("personal_code").asString();
            assertThat(record.propertyNames()).as(code).containsExactlyElementsOf(DELETED_FIELDS);
            assertThat(record.get("personal_code").isString()).as(code).isTrue();
            assertThat(code).matches("^[0-9]+$");
            assertThat(record.get("deleted").isBoolean() && record.get("deleted").asBoolean()).as(code).isTrue();
            assertThat(record.get("deleted_on").asString()).as(code).matches("^\\d{4}-\\d{2}-\\d{2}$");
            assertThat(record.get("last_updated").asString()).as(code).matches("^\\d{4}-\\d{2}-\\d{2}$");
            assertThat(LocalDate.parse(record.get("last_updated").asString())).as(code)
                    .isAfterOrEqualTo(deletedOn(record));
        }
    }

    @Test
    void ec001ARecordsOwnDeletedOnIncludesIt() {
        JsonNode someone = http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE).get(30);

        JsonNode body = http.ok("?deleted_since=" + someone.get("deleted_on").asString());

        assertThat(codesInOrder(body.get("results"))).contains(someone.get("personal_code").asString());
    }

    @Test
    void ec002RecordsSharingADeletedOnAreOrderedByPersonalCode() {
        Map<String, List<String>> codesByDate = new TreeMap<>();
        http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE).forEach(record -> codesByDate
                .computeIfAbsent(record.get("deleted_on").asString(), date -> new ArrayList<>())
                .add(record.get("personal_code").asString()));

        List<List<String>> ties = codesByDate.values().stream().filter(codes -> codes.size() > 1).toList();
        assertThat(ties).isNotEmpty().allSatisfy(codes -> assertThat(codes).isSorted());
    }

    @Test
    void ec007LastUpdatedPlaysNoPartInTheFilter() {
        // Records updated after the date but deleted before it are not returned.
        List<JsonNode> all = http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE);
        long expected = all.stream().filter(record -> !deletedOn(record).isBefore(LocalDate.parse(MID_DATE))).count();
        long updatedSince = all.stream().filter(record -> !LocalDate.parse(record.get("last_updated").asString())
                .isBefore(LocalDate.parse(MID_DATE))).count();

        assertThat(updatedSince).isGreaterThan(expected);
        assertThat(http.ok("?deleted_since=" + MID_DATE).get("pagination").get("results").asLong())
                .isEqualTo(expected);
    }

    @Test
    void defaultSearchMatchesItsGoldenFile() throws IOException {
        assertThat(http.get(DEFAULT_SEARCH).getBody()).isEqualTo(golden("deleted_default_page1.json"));
    }

    // US2: paging.

    @Test
    void ac006DefaultsAreTheFirstPageOfFiftyHoldingEveryRecord() {
        JsonNode body = http.ok(DEFAULT_SEARCH);
        JsonNode pagination = body.get("pagination");

        assertThat(pagination.get("current_page").asLong()).isEqualTo(1);
        assertThat(pagination.get("results_per_page").asLong()).isEqualTo(50);
        assertThat(pagination.get("pages").asLong()).isEqualTo(1);
        assertThat(pagination.get("more_pages").asBoolean()).isFalse();
        assertThat(body.get("results")).hasSize(DATASET_SIZE);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 7, 15, DATASET_SIZE, 50})
    void ac007AndSc002WalkingEveryPageReturnsEachRecordOnceInOrder(int perPage) {
        List<String> expected = codesInOrder(http.ok(DEFAULT_SEARCH).get("results"));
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
            walked.addAll(codesInOrder(body.get("results")));
        }

        assertThat(walked).hasSize(DATASET_SIZE).doesNotHaveDuplicates().isEqualTo(expected);
    }

    @Test
    void ac008APagePastTheLastIsEmpty() {
        JsonNode body = http.ok(DEFAULT_SEARCH + "&page=2");

        assertThat(body.get("results")).isEmpty();
        JsonNode pagination = body.get("pagination");
        assertThat(pagination.get("current_page").asLong()).isEqualTo(2);
        assertThat(pagination.get("results").asLong()).isEqualTo(DATASET_SIZE);
        assertThat(pagination.get("pages").asLong()).isEqualTo(1);
        assertThat(pagination.get("results_per_page").asLong()).isEqualTo(50);
        assertThat(pagination.get("more_pages").asBoolean()).isFalse();
    }

    @Test
    void ac009APageSizeLargerThanTheMatchesPutsEveryoneOnPageOne() {
        JsonNode body = http.ok("?deleted_since=" + MID_DATE + "&per_page=21");

        assertThat(body.get("results")).hasSize(20);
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
        assertThat(http.get(DEFAULT_SEARCH + "&per_page=015&page=003").getBody())
                .isEqualTo(http.get(DEFAULT_SEARCH + "&per_page=15&page=3").getBody());
    }

    @Test
    void lastPageOfFifteenMatchesItsGoldenFile() throws IOException {
        assertThat(http.get(DEFAULT_SEARCH + "&per_page=15&page=3").getBody())
                .isEqualTo(golden("deleted_per_page15_page3.json"));
    }

    // US3: deleted people are neither office holders nor leavers.

    @Test
    void ac010AndSc004NoDeletedRecordSharesAPersonalCodeWithAnOfficeHolderOrALeaver() {
        Set<String> deleted = Set.copyOf(codesInOrder(http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE)));
        List<String> officeHolders = codesInOrder(http.walk(PEOPLE, "updated_since=" + BEFORE_EVERY_RECORD, 500));
        List<String> leavers = codesInOrder(http.walk(LEAVERS, "left_since=" + BEFORE_EVERY_RECORD, 500));

        assertThat(deleted).hasSize(DATASET_SIZE);
        assertThat(officeHolders).hasSize(120).doesNotContain("").doesNotContainAnyElementsOf(deleted);
        assertThat(leavers).hasSize(60).doesNotContain("").doesNotContainAnyElementsOf(deleted);
    }

    @Test
    void ac011WalkingEveryPeopleAndLeaversPageFindsNoDeletedRecord() {
        Set<String> deleted = Set.copyOf(codesInOrder(http.searchAll(BEFORE_EVERY_RECORD, DATASET_SIZE)));

        assertThat(codesInOrder(http.walk(PEOPLE, "updated_since=" + BEFORE_EVERY_RECORD, 7)))
                .hasSize(120).doesNotContainAnyElementsOf(deleted);
        assertThat(codesInOrder(http.walk(LEAVERS, "left_since=" + BEFORE_EVERY_RECORD, 7)))
                .hasSize(60).doesNotContainAnyElementsOf(deleted);
    }

    // US5: credentials.

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {"null", "Bearer wrong", "Basic dXNlcjpwYXNz"})
    void ac017RequestsWithoutAValidTokenAreRefused(String authorization) {
        ResponseEntity<String> response = http.send(HttpMethod.GET, DEFAULT_SEARCH, authorization);

        assertUnauthorized(response);
        assertThat(json(response).has("results")).isFalse();
        assertThat(json(response).has("pagination")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?deleted_since=", DEFAULT_SEARCH + "&foo=1", DEFAULT_SEARCH + "&page=0",
        DEFAULT_SEARCH + "&page=1&page=2"})
    void ac018AuthenticationIsCheckedFirst(String suffix) {
        assertUnauthorized(http.send(HttpMethod.GET, suffix, "Bearer wrong"));
        assertUnauthorized(http.send(HttpMethod.GET, suffix, null));
    }

    // US4: invalid requests ({s} is the search with a valid deleted_since).

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        '' | deleted_since is required.
        ?deleted_since= | deleted_since is required.
        ?deleted_since=yesterday | deleted_since must be a valid date.
        ?deleted_since=2025-06-01T00:00:00Z | deleted_since must be a valid date.
        ?deleted_since=2025-02-30 | deleted_since must be a valid date.
        ?deleted_since=%EF%BC%92%EF%BC%90%EF%BC%92%EF%BC%95-01-01 | deleted_since must be a valid date.
        {s}&page=0 | page must be a positive whole number.
        {s}&page=-1 | page must be a positive whole number.
        {s}&page=1.5 | page must be a positive whole number.
        {s}&page=abc | page must be a positive whole number.
        {s}&page= | page must be a positive whole number.
        {s}&page=9223372036854775808 | page must be a positive whole number.
        {s}&per_page=0 | per_page must be a positive whole number.
        {s}&per_page=-1 | per_page must be a positive whole number.
        {s}&per_page=1.5 | per_page must be a positive whole number.
        {s}&per_page=abc | per_page must be a positive whole number.
        {s}&per_page= | per_page must be a positive whole number.
        {s}&per_page=9223372036854775808 | per_page must be a positive whole number.
        {s}&foo=1 | Unsupported query parameter.
        {s}&updated_since=2000-01-01 | Unsupported query parameter.
        {s}&include_previous_appointments=true | Unsupported query parameter.
        {s}&left_since=2000-01-01 | Unsupported query parameter.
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
    @ValueSource(strings = {"", "?deleted_since=yesterday", DEFAULT_SEARCH + "&foo=1"})
    void ec009AnUnacceptableMediaTypeIs406BeforeAnyParameterIsChecked(String suffix) {
        assertError(http.getAccepting(suffix, "text/plain"), 406, NOT_ACCEPTABLE);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        ?deleted_since=bad&page=0&per_page=0 | deleted_since must be a valid date.
        {s}&page=0&per_page=0 | page must be a positive whole number.
        ?deleted_since=bad&foo=1 | Unsupported query parameter.
        ?deleted_since=bad&page=1&page=2 | Query parameters must not be repeated.
        """)
    void ec009TheFirstFailingCheckDecidesTheResponse(String abbreviated, String message) {
        assertError(http.get(abbreviated.replace("{s}", DEFAULT_SEARCH)), 400, message);
    }

    @Test
    void fr004ACallersCorrelationIdIsEchoedOnErrorsAndEqualsTheTraceId() {
        ResponseEntity<String> response = http.getWithHeader("?deleted_since=bad", CORRELATION_ID, "deleted-check-2");

        JsonNode body = assertError(response, 400, DELETED_SINCE_INVALID);
        assertThat(response.getHeaders().getFirst(CORRELATION_ID)).isEqualTo("deleted-check-2");
        assertThat(body.get("traceId").asString()).isEqualTo("deleted-check-2");
    }

    @Test
    void fr004ACallersCorrelationIdIsEchoedAndOneIsGeneratedOtherwise() {
        ResponseEntity<String> echoed = http.getWithHeader(DEFAULT_SEARCH, CORRELATION_ID, "deleted-check-1");
        assertThat(echoed.getStatusCode().value()).isEqualTo(200);
        assertThat(echoed.getHeaders().getFirst(CORRELATION_ID)).isEqualTo("deleted-check-1");

        String generated = http.get(DEFAULT_SEARCH).getHeaders().getFirst(CORRELATION_ID);
        assertThat(generated).isNotBlank();
    }

    private static LocalDate deletedOn(JsonNode record) {
        return LocalDate.parse(record.get("deleted_on").asString());
    }
}
