package uk.gov.hmcts.ctam.jo.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;
import uk.gov.hmcts.ctam.jo.testsupport.PeopleFixtures;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures.DEFAULT;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures.EMPTY;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures.FIRST_ID;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures.MINIMAL;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures.NO_OFFICE_HOLDERS;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures.SECOND_ID;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures.THIRD_ID;
import static uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures.repository;

/**
 * Loading, ordering and every start-up rule for a configured leavers fixture (017 FR-036, data-model.md § 4).
 */
class FixtureLeaversRepositoryTest {

    private static final String INVALID = "classpath:leavers/invalid/";

    /**
     * The broken record in every invalid fixture is minimal.json's leaver aaaaaaaa-…, second in the file.
     */
    private static final String BROKEN_ID = SECOND_ID;

    @Test
    void theMinimalFixtureIsHeldByLeftOnThenIdWhateverTheFileOrder() {
        assertThat(repository(MINIMAL).findAll()).extracting(LeaverRecord::getId)
                .containsExactly(FIRST_ID, SECOND_ID, THIRD_ID);
    }

    @Test
    void everyFieldIsLoaded() {
        LeaverRecord first = repository(MINIMAL).findAll().get(0);

        assertThat(first).isEqualTo(LeaverRecord.builder().id(FIRST_ID).perId(2L).personalCode("22").leaver(true)
                                            .leftOn(LocalDate.parse("2020-05-10"))
                                            .lastUpdated(LocalDate.parse("2020-06-01")).build());
    }

    @Test
    void theShippedFixtureLoadsAgainstTheShippedOfficeHolders() {
        assertThat(repository(DEFAULT, "classpath:people/office_holders.json").findAll()).hasSize(60);
    }

    @Test
    void emptyFixtureIsValid() {
        assertThat(repository(EMPTY).findAll()).isEmpty();
    }

    @Test
    void theHeldListCannotBeChanged() {
        assertThat(repository(MINIMAL).findAll()).isUnmodifiable();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        not-an-array.json | must be a JSON array of leavers
        record-not-an-object.json | must be a JSON object (record at position 2)
        missing-id.json | id must be a lower-case UUID (record at position 2)
        upper-case-id.json | id must be a lower-case UUID (record at position 2)
        missing-key.json | left_on is required (L)
        null-required.json | personal_code is required (L)
        unknown-key.json | nickname is not a known key (L)
        string-per-id.json | per_id must be an integer (L)
        string-boolean.json | leaver must be a boolean (L)
        impossible-date.json | left_on must be a YYYY-MM-DD date (L)
        per-id-zero.json | per_id must be greater than 0 (L)
        per-id-negative.json | per_id must be greater than 0 (L)
        personal-code-letters.json | personal_code must be digits only (L)
        personal-code-empty.json | personal_code must be digits only (L)
        personal-code-non-ascii-digits.json | personal_code must be digits only (L)
        duplicate-id.json | duplicate id (leaver bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb)
        duplicate-per-id.json | duplicate per_id (L)
        duplicate-personal-code.json | duplicate personal_code (L)
        leaver-false.json | leaver must be true (L)
        last-updated-before-left-on.json | last_updated must be on or after left_on (L)
        two-broken.json | per_id must be greater than 0 (leaver bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb)
        """)
    void everyBrokenRuleStopsStartUpNamingTheRuleAndTheRecord(String file, String rule) {
        // (L) stands for the broken leaver.
        String expected = rule.replace("(L)", "(leaver " + BROKEN_ID + ")");
        assertThatIllegalStateException()
                .isThrownBy(() -> repository(INVALID + file))
                .withMessage("Invalid leavers fixture " + INVALID + file + ": " + expected);
    }

    // L-8: leavers and office holders are different people (FR-034, Clarifications Q1 and Q2). The clashing values
    // are the first office holder's of the People minimal.json.

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        clash-id.json | id {O} is also an office holder's | {O}
        clash-per-id.json | per_id 900001 is also an office holder's | {L}
        clash-personal-code.json | personal_code 9100001 is also an office holder's | {L}
        """)
    void anyLeaverWhoSharesAnIdentifierWithAnOfficeHolderStopsStartUp(String file, String abbreviatedRule,
                                                                         String abbreviatedLeaver) {
        // {O} is the first office holder's id, {L} the broken leaver's.
        String rule = abbreviatedRule.replace("{O}", PeopleFixtures.FIRST_ID);
        String leaver = abbreviatedLeaver.replace("{O}", PeopleFixtures.FIRST_ID).replace("{L}", BROKEN_ID);
        assertThatIllegalStateException()
                .isThrownBy(() -> repository(INVALID + file, PeopleFixtures.MINIMAL))
                .withMessage("Invalid leavers fixture " + INVALID + file + ": " + rule + " (leaver " + leaver + ")");
    }

    @Test
    void withNoOfficeHoldersNothingCanClash() {
        assertThat(repository(INVALID + "clash-per-id.json", NO_OFFICE_HOLDERS).findAll()).hasSize(2);
    }

    @Test
    void theMinimalLeaversDoNotClashWithTheMinimalOfficeHolders() {
        assertThat(repository(MINIMAL, PeopleFixtures.MINIMAL).findAll()).hasSize(3);
    }

    @Test
    void theSameBrokenFixtureReportsTheSameFirstFailureEveryTime() {
        String expected = "Invalid leavers fixture " + INVALID + "two-broken.json: per_id must be greater than 0 "
                          + "(leaver " + FIRST_ID + ")";
        for (int load = 0; load < 5; load++) {
            assertThatIllegalStateException().isThrownBy(() -> repository(INVALID + "two-broken.json"))
                    .withMessage(expected);
        }
    }

    @Test
    void theRecordsOwnRulesComeBeforeTheClashCheck() {
        // A leaver whose per_id is an office holder's and whose last_updated is before left_on breaks L-7 first.
        String file = "clash-and-last-updated-before-left-on.json";
        assertThatIllegalStateException()
                .isThrownBy(() -> repository(INVALID + file, PeopleFixtures.MINIMAL))
                .withMessage("Invalid leavers fixture " + INVALID + file + ": last_updated must be on or after left_on "
                             + "(leaver " + SECOND_ID + ")");
    }

    @Test
    void fixtureThatIsNotJsonStopsStartUp() {
        assertThatIllegalStateException()
                .isThrownBy(() -> repository(INVALID + "not-json.json"))
                .withMessageStartingWith("Invalid leavers fixture " + INVALID + "not-json.json: not valid JSON: ");
    }

    @Test
    void missingFixtureStopsStartUp() {
        assertThatIllegalStateException()
                .isThrownBy(() -> repository("classpath:leavers/missing.json"))
                .withMessage("Invalid leavers fixture classpath:leavers/missing.json: resource not found");
    }
}
