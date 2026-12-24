package uk.gov.hmcts.ctam.jo.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;
import uk.gov.hmcts.ctam.jo.testsupport.LeaversFixtures;
import uk.gov.hmcts.ctam.jo.testsupport.PeopleFixtures;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedFixtures.DEFAULT;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedFixtures.EMPTY;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedFixtures.FIRST_CODE;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedFixtures.MINIMAL;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedFixtures.SECOND_CODE;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedFixtures.THIRD_CODE;
import static uk.gov.hmcts.ctam.jo.testsupport.DeletedFixtures.repository;

/**
 * Loading, ordering and every start-up rule for a configured deleted-records fixture (018 FR-036, data-model.md § 4).
 */
class FixtureDeletedRepositoryTest {

    private static final String INVALID = "classpath:deleted/invalid/";

    /**
     * The broken record in every invalid fixture is the second in the file, with personal_code "9" unless its code is
     * what is broken.
     */
    private static final String BROKEN_CODE = "9";

    @Test
    void theMinimalFixtureIsHeldByDeletedOnThenPersonalCodeAsText() {
        // "10" sorts before "9" as text; as numbers it would come after (EC-011).
        assertThat(repository(MINIMAL).findAll()).extracting(DeletedRecord::getPersonalCode)
                .containsExactly(FIRST_CODE, SECOND_CODE, THIRD_CODE);
    }

    @Test
    void everyFieldIsLoaded() {
        DeletedRecord first = repository(MINIMAL).findAll().get(0);

        assertThat(first).isEqualTo(DeletedRecord.builder().personalCode(FIRST_CODE).deleted(true)
                                             .deletedOn(LocalDate.parse("2020-05-10"))
                                             .lastUpdated(LocalDate.parse("2020-06-01")).build());
    }

    @Test
    void theShippedFixtureLoadsAgainstTheShippedOfficeHoldersAndLeavers() {
        assertThat(repository(DEFAULT, PeopleFixtures.DEFAULT, LeaversFixtures.DEFAULT).findAll()).hasSize(40);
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
        not-an-array.json | must be a JSON array of deleted records
        record-not-an-object.json | must be a JSON object (record at position 2)
        missing-personal-code.json | personal_code must be digits only (record at position 2)
        personal-code-letters.json | personal_code must be digits only (record at position 2)
        personal-code-empty.json | personal_code must be digits only (record at position 2)
        personal-code-non-ascii-digits.json | personal_code must be digits only (record at position 2)
        numeric-personal-code.json | personal_code must be digits only (record at position 2)
        missing-key.json | deleted_on is required (D)
        null-required.json | last_updated is required (D)
        unknown-key.json | id is not a known key (D)
        string-boolean.json | deleted must be a boolean (D)
        impossible-date.json | deleted_on must be a YYYY-MM-DD date (D)
        duplicate-personal-code.json | duplicate personal_code (deleted record 10)
        deleted-false.json | deleted must be true (D)
        last-updated-before-deleted-on.json | last_updated must be on or after deleted_on (D)
        two-broken.json | deleted must be true (deleted record 10)
        """)
    void everyBrokenRuleStopsStartUpNamingTheRuleAndTheRecord(String file, String rule) {
        // (D) stands for the broken deleted record.
        String expected = rule.replace("(D)", "(deleted record " + BROKEN_CODE + ")");
        assertThatIllegalStateException()
                .isThrownBy(() -> repository(INVALID + file))
                .withMessage("Invalid deleted fixture " + INVALID + file + ": " + expected);
    }

    @Test
    void theSameBrokenFixtureReportsTheSameFirstFailureEveryTime() {
        String expected = "Invalid deleted fixture " + INVALID + "two-broken.json: deleted must be true "
                          + "(deleted record 10)";
        for (int load = 0; load < 5; load++) {
            assertThatIllegalStateException().isThrownBy(() -> repository(INVALID + "two-broken.json"))
                    .withMessage(expected);
        }
    }

    @Test
    void codesThatDifferOnlyByALeadingZeroAreDifferentRecordsOrderedAsText() {
        // "07100001" and "7100001" are the same number but different codes; "0" sorts before "7" (EC-011).
        assertThat(repository("classpath:deleted/leading-zero-distinct.json").findAll())
                .extracting(DeletedRecord::getPersonalCode).containsExactly("07100001", "7100001");
    }

    @Test
    void theRecordsOwnRulesComeBeforeTheClashCheck() {
        // A record whose code is an office holder's and whose deleted is false breaks D-5 first.
        String file = "clash-and-deleted-false.json";
        assertThatIllegalStateException()
                .isThrownBy(() -> repository(INVALID + file, PeopleFixtures.MINIMAL, LeaversFixtures.MINIMAL))
                .withMessage("Invalid deleted fixture " + INVALID + file + ": deleted must be true "
                             + "(deleted record 9100001)");
    }

    // D-7: deleted people are neither office holders nor leavers (FR-034, Clarifications Q1). The clashing codes are
    // the first office holder's in the People minimal.json and a leaver's in the leavers minimal.json.

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        clash-office-holder.json | 9100001 | an office holder's
        clash-leaver.json | 11 | a leaver's
        """)
    void anyRecordWhoseCodeIsAnOfficeHoldersOrALeaversStopsStartUp(String file, String code, String whose) {
        assertThatIllegalStateException()
                .isThrownBy(() -> repository(INVALID + file, PeopleFixtures.MINIMAL, LeaversFixtures.MINIMAL))
                .withMessage("Invalid deleted fixture " + INVALID + file + ": personal_code " + code + " is also "
                             + whose + " (deleted record " + code + ")");
    }

    @ParameterizedTest
    @CsvSource({"clash-office-holder.json", "clash-leaver.json"})
    void withNoOfficeHoldersOrLeaversNothingCanClash(String file) {
        assertThat(repository(INVALID + file).findAll()).hasSize(2);
    }

    @Test
    void theMinimalRecordsDoNotClashWithTheMinimalOfficeHoldersOrLeavers() {
        assertThat(repository(MINIMAL, PeopleFixtures.MINIMAL, LeaversFixtures.MINIMAL).findAll()).hasSize(3);
    }

    @Test
    void fixtureThatIsNotJsonStopsStartUp() {
        assertThatIllegalStateException()
                .isThrownBy(() -> repository(INVALID + "not-json.json"))
                .withMessageStartingWith("Invalid deleted fixture " + INVALID + "not-json.json: not valid JSON: ");
    }

    @Test
    void missingFixtureStopsStartUp() {
        assertThatIllegalStateException()
                .isThrownBy(() -> repository("classpath:deleted/missing.json"))
                .withMessage("Invalid deleted fixture classpath:deleted/missing.json: resource not found");
    }
}
