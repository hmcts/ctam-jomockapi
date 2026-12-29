package uk.gov.hmcts.ctam.jo.repository;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * D-7's precedence, on the validator directly (018 tasks T022). No pair of valid fixtures can hold a code that is both
 * an office holder's and a leaver's, because leavers rule L-8 refuses it, so the code sets are built by hand here.
 */
class DeletedDatasetValidatorTest {

    private static final DeletedRecord RECORD = DeletedRecord.builder().personalCode("123").deleted(true)
            .deletedOn(LocalDate.parse("2021-03-01")).lastUpdated(LocalDate.parse("2021-03-01")).build();

    @Test
    void codeThatIsBothAnOfficeHoldersAndALeaversIsReportedAsTheOfficeHoldersFirst() {
        DeletedDatasetValidator validator = new DeletedDatasetValidator(Set.of("123"), Set.of("123"));

        assertThatThrownBy(() -> validator.checkRecord(RECORD)).isInstanceOf(FixtureRuleException.class)
                .hasMessage("personal_code 123 is also an office holder's (deleted record 123)");
    }

    @Test
    void codesAreComparedAsExactText() {
        // "0123" and "123" are the same number but different codes (EC-011).
        DeletedDatasetValidator validator = new DeletedDatasetValidator(Set.of("0123"), Set.of("123.0", " 123"));

        assertThatCode(() -> validator.checkRecord(RECORD)).doesNotThrowAnyException();
    }
}
