package uk.gov.hmcts.ctam.jo.repository;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.ctam.jo.testsupport.JsonTrees;
import uk.gov.hmcts.ctam.jo.testsupport.PeopleFixtures;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The shipped deleted-records fixture follows every generation rule (018 data-model.md § 3, DG-1 to DG-9; FR-031,
 * FR-032, FR-034, FR-035), so it is verified on every build however it was produced. These rules describe the default
 * dataset only; start-up checks a configured fixture against the D-rules instead. Failure messages name the record's
 * personal_code.
 */
class DeletedFixtureRulesTest {

    private static final Path FIXTURE = Path.of("src/main/resources/people/deleted.json");

    private static final Path OFFICE_HOLDERS = Path.of("src/main/resources/people/office_holders.json");

    private static final Path LEAVERS = Path.of("src/main/resources/people/leavers.json");

    private static final List<String> KEYS = List.of("personal_code", "deleted", "deleted_on", "last_updated");

    private static String text;

    private static List<JsonNode> records;

    @BeforeAll
    static void readFixture() throws IOException {
        text = Files.readString(FIXTURE, StandardCharsets.UTF_8);
        records = elements(JsonTrees.parse(text));
    }

    @Test
    void dg01ThereAreExactly40Records() {
        assertThat(records).hasSize(40);
    }

    @Test
    void dg02PersonalCodesAreSevenDigitsInStepsOfSevenFrom7100001() {
        assertThat(records).allSatisfy(record -> assertThat(record.get("personal_code").isString()).isTrue());
        assertThat(records.stream().map(DeletedFixtureRulesTest::code).toList())
                .allSatisfy(code -> assertThat(code).matches("^[1-9][0-9]{6}$"))
                .doesNotHaveDuplicates()
                .containsExactlyInAnyOrderElementsOf(
                        LongStream.range(0, 40).mapToObj(index -> String.valueOf(7100001 + 7 * index)).toList());
    }

    @Test
    void dg03EveryRecordIsDeleted() {
        assertThat(records).allSatisfy(record -> assertThat(record.get("deleted").isBoolean()
                                                            && record.get("deleted").asBoolean())
                .as(code(record)).isTrue());
    }

    @Test
    void dg04EveryDeletedOnIsInRangeAndOnOrBeforeTheReferenceDate() {
        LocalDate referenceDate = PeopleFixtures.properties(PeopleFixtures.DEFAULT).referenceDate();
        assertThat(records).allSatisfy(record -> assertThat(deletedOn(record)).as(code(record))
                .isBetween(LocalDate.parse("2019-01-01"), LocalDate.parse("2025-12-31"))
                .isBeforeOrEqualTo(referenceDate));
    }

    @Test
    void dg04DeletedOnCoversFiveYearsAndEveryMonthOfTheYear() {
        assertThat(distinct(record -> deletedOn(record).getYear())).hasSizeGreaterThanOrEqualTo(5);
        assertThat(distinct(record -> deletedOn(record).getMonthValue())).hasSize(12);
    }

    @Test
    void dg05AtLeastTwoRecordsShareADeletedOn() {
        assertThat(distinct(DeletedFixtureRulesTest::deletedOn)).hasSizeLessThan(records.size());
    }

    @Test
    void dg06LastUpdatedIsTheSameDayForSomeAndUpTo180DaysLaterForOthers() {
        List<Long> daysLater = records.stream()
                .map(record -> ChronoUnit.DAYS.between(deletedOn(record), date(record.get("last_updated")))).toList();
        assertThat(daysLater).allSatisfy(days -> assertThat(days).isBetween(0L, 180L));
        assertThat(daysLater.stream().filter(days -> days == 0)).hasSizeGreaterThanOrEqualTo(8);
        assertThat(daysLater.stream().filter(days -> days > 0)).hasSizeGreaterThanOrEqualTo(8);
    }

    @Test
    void dg07NoPersonalCodeIsAnOfficeHoldersOrALeavers() throws IOException {
        for (Path other : List.of(OFFICE_HOLDERS, LEAVERS)) {
            List<JsonNode> people = elements(JsonTrees.parse(Files.readString(other, StandardCharsets.UTF_8)));
            Set<String> held = people.stream().map(DeletedFixtureRulesTest::code).collect(Collectors.toSet());
            assertThat(held).as(other.toString()).hasSize(people.size()).doesNotContain("");
            assertThat(records).as(other.toString()).noneMatch(record -> held.contains(code(record)));
        }
    }

    @Test
    void dg08KeysAreInContractOrder() {
        assertThat(records).allSatisfy(record -> assertThat(record.propertyNames()).as(code(record))
                .containsExactlyElementsOf(KEYS));
    }

    @Test
    void dg08TheFileUsesTwoSpaceIndentation() {
        assertThat(text.lines()).allSatisfy(line -> assertThat(line).matches("^(\\S|  \\S|    \\S).*$"));
    }

    @Test
    void dg08TheFileWritesNoCharacterAsAnEscape() {
        assertThat(text).doesNotContain("\\u");
    }

    @Test
    void dg09RecordsAreWrittenInPersonalCodeOrderNotServedOrder() {
        List<String> codes = records.stream().map(DeletedFixtureRulesTest::code).toList();
        assertThat(codes).isSorted();
        List<String> served = records.stream()
                .sorted(Comparator.comparing(DeletedFixtureRulesTest::deletedOn)
                                .thenComparing(DeletedFixtureRulesTest::code))
                .map(DeletedFixtureRulesTest::code).toList();
        assertThat(served).as("the repository's sort must have work to do").isNotEqualTo(codes);
    }

    private static <T> Set<T> distinct(Function<JsonNode, T> value) {
        return records.stream().map(value).collect(Collectors.toSet());
    }

    private static String code(JsonNode record) {
        return record.get("personal_code").asString();
    }

    private static LocalDate deletedOn(JsonNode record) {
        return date(record.get("deleted_on"));
    }

    private static LocalDate date(JsonNode node) {
        return LocalDate.parse(node.asString());
    }

    private static List<JsonNode> elements(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).toList();
    }
}
