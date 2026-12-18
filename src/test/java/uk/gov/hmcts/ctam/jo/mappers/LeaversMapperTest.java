package uk.gov.hmcts.ctam.jo.mappers;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.ctam.jo.domain.LeaverResponse;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every fixture field reaches the response unchanged (017 FR-021).
 */
class LeaversMapperTest {

    @Test
    void everyFieldIsCopied() {
        LeaverRecord record = LeaverRecord.builder().id("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa").perId(800007L)
                .personalCode("8100043").leaver(true).leftOn(LocalDate.parse("2021-03-01"))
                .lastUpdated(LocalDate.parse("2021-04-15")).build();

        assertThat(Mappers.getMapper(LeaversMapper.class).toResponse(record)).isEqualTo(
                new LeaverResponse("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", 800007L, "8100043", true,
                                   LocalDate.parse("2021-03-01"), LocalDate.parse("2021-04-15")));
    }
}
