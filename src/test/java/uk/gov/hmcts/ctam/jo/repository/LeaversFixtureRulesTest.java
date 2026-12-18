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
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The shipped leavers fixture follows every generation rule (017 data-model.md § 3, LG-1 to LG-9; FR-031, FR-034,
 * FR-035), so it is verified on every build however it was produced. These rules describe the default dataset only;
 * start-up checks a configured fixture against the L-rules instead. Failure messages name the leaver's id.
 */
class LeaversFixtureRulesTest {

    private static final Path FIXTURE = Path.of("src/main/resources/people/leavers.json");

    private static final Path OFFICE_HOLDERS = Path.of("src/main/resources/people/office_holders.json");

    private static final List<String> KEYS =
            List.of("id", "per_id", "personal_code", "leaver", "left_on", "last_updated");

    private static String text;

    private static List<JsonNode> leavers;

    @BeforeAll
    static void readFixture() throws IOException {
        text = Files.readString(FIXTURE, StandardCharsets.UTF_8);
        leavers = elements(JsonTrees.parse(text));
    }

    @Test
    void lg01ThereAreExactly60Leavers() {
        assertThat(leavers).hasSize(60);
    }

    @Test
    void lg02IdsAreUniqueLowerCaseVersion4Uuids() {
        assertThat(leavers).allSatisfy(leaver -> assertThat(id(leaver))
                .matches("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$"));
        assertThat(leavers.stream().map(LeaversFixtureRulesTest::id).distinct()).hasSize(60);
    }

    @Test
    void lg03PerIdsAndPersonalCodesFollowTheirRanges() {
        assertThat(leavers.stream().map(leaver -> leaver.get("per_id").asLong()).toList())
                .doesNotHaveDuplicates()
                .containsExactlyInAnyOrderElementsOf(LongStream.rangeClosed(800001, 800060).boxed().toList());
        assertThat(leavers.stream().map(leaver -> leaver.get("personal_code").asString()).toList())
                .doesNotHaveDuplicates()
                .containsExactlyInAnyOrderElementsOf(
                        LongStream.range(0, 60).mapToObj(index -> String.valueOf(8100001 + 7 * index)).toList());
    }

    @Test
    void lg04EveryLeaverIsALeaver() {
        assertThat(leavers).allSatisfy(leaver -> assertThat(leaver.get("leaver").isBoolean()
                                                            && leaver.get("leaver").asBoolean())
                .as(id(leaver)).isTrue());
    }

    @Test
    void lg05EveryLeftOnIsInRangeAndOnOrBeforeTheReferenceDate() {
        LocalDate referenceDate = PeopleFixtures.properties(PeopleFixtures.DEFAULT).referenceDate();
        assertThat(leavers).allSatisfy(leaver -> assertThat(leftOn(leaver)).as(id(leaver))
                .isBetween(LocalDate.parse("2019-01-01"), LocalDate.parse("2025-12-31"))
                .isBeforeOrEqualTo(referenceDate));
    }

    @Test
    void lg05LeftOnCoversFiveYearsAndEveryMonthOfTheYear() {
        assertThat(distinct(leaver -> leftOn(leaver).getYear())).hasSizeGreaterThanOrEqualTo(5);
        assertThat(distinct(leaver -> leftOn(leaver).getMonthValue())).hasSize(12);
    }

    @Test
    void lg06AtLeastTwoLeaversShareALeftOn() {
        assertThat(distinct(LeaversFixtureRulesTest::leftOn)).hasSizeLessThan(leavers.size());
    }

    @Test
    void lg07LastUpdatedIsTheSameDayForSomeAndUpTo180DaysLaterForOthers() {
        List<Long> daysLater = leavers.stream()
                .map(leaver -> ChronoUnit.DAYS.between(leftOn(leaver), date(leaver.get("last_updated")))).toList();
        assertThat(daysLater).allSatisfy(days -> assertThat(days).isBetween(0L, 180L));
        assertThat(daysLater.stream().filter(days -> days == 0)).hasSizeGreaterThanOrEqualTo(10);
        assertThat(daysLater.stream().filter(days -> days > 0)).hasSizeGreaterThanOrEqualTo(10);
    }

    @Test
    void lg08NoLeaverSharesAnIdentifierWithAnOfficeHolder() throws IOException {
        List<JsonNode> officeHolders =
                elements(JsonTrees.parse(Files.readString(OFFICE_HOLDERS, StandardCharsets.UTF_8)));
        for (String field : List.of("id", "per_id", "personal_code")) {
            Set<String> held = officeHolders.stream().map(holder -> holder.get(field).asString())
                    .collect(Collectors.toSet());
            assertThat(held).as(field).hasSize(officeHolders.size()).doesNotContain("");
            assertThat(leavers).as(field).noneMatch(leaver -> held.contains(leaver.get(field).asString()));
        }
    }

    @Test
    void lg09KeysAreInContractOrder() {
        assertThat(leavers).allSatisfy(leaver -> assertThat(leaver.propertyNames()).as(id(leaver))
                .containsExactlyElementsOf(KEYS));
    }

    @Test
    void lg09TheFileUsesTwoSpaceIndentation() {
        assertThat(text.lines()).allSatisfy(line -> assertThat(line).matches("^(\\S|  \\S|    \\S).*$"));
    }

    @Test
    void lg09TheFileWritesNoCharacterAsAnEscape() {
        assertThat(text).doesNotContain("\\u");
    }

    private static <T> Set<T> distinct(Function<JsonNode, T> value) {
        return leavers.stream().map(value).collect(Collectors.toSet());
    }

    private static String id(JsonNode leaver) {
        return leaver.get("id").asString();
    }

    private static LocalDate leftOn(JsonNode leaver) {
        return date(leaver.get("left_on"));
    }

    private static LocalDate date(JsonNode node) {
        return LocalDate.parse(node.asString());
    }

    private static List<JsonNode> elements(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).toList();
    }
}
