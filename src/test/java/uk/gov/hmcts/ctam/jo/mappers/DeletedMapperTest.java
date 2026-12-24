package uk.gov.hmcts.ctam.jo.mappers;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.ctam.jo.domain.DeletedResponse;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every fixture field reaches the response unchanged (018 FR-021).
 */
class DeletedMapperTest {

    @Test
    void everyFieldIsCopied() {
        DeletedRecord deletedRecord = DeletedRecord.builder().personalCode("7100043").deleted(true)
                .deletedOn(LocalDate.parse("2021-03-01")).lastUpdated(LocalDate.parse("2021-04-15")).build();

        assertThat(Mappers.getMapper(DeletedMapper.class).toResponse(deletedRecord)).isEqualTo(
                new DeletedResponse("7100043", true, LocalDate.parse("2021-03-01"), LocalDate.parse("2021-04-15")));
    }
}
