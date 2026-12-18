package uk.gov.hmcts.ctam.jo.services;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.ctam.jo.domain.LeaverApiResponse;
import uk.gov.hmcts.ctam.jo.domain.LeaverResponse;
import uk.gov.hmcts.ctam.jo.domain.PaginationResponse;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;
import uk.gov.hmcts.ctam.jo.exceptions.InvalidQueryParameterException;
import uk.gov.hmcts.ctam.jo.mappers.LeaversMapper;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.LEFT_SINCE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.LEFT_SINCE_REQUIRED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.PAGE_INVALID;

/**
 * The leavers service with real parsing, paging and mapping over a stubbed repository (017 US1, US2, US4).
 */
class LeaversServiceTest {

    /**
     * 60 leavers, three per day from 2024-01-01, so ties on left_on are ordered by id (EC-002). Each record last
     * changed 400 days after it left, so a filter on last_updated would give different counts (EC-007).
     */
    static final List<LeaverRecord> MANY = IntStream.range(0, 60)
            .mapToObj(index -> leaver("%08d-0000-4000-8000-000000000000".formatted(59 - index),
                                      LocalDate.parse("2024-01-01").plusDays(index / 3)))
            .sorted(Comparator.comparing(LeaverRecord::getLeftOn).thenComparing(LeaverRecord::getId))
            .toList();

    static LeaversService service(List<LeaverRecord> leavers) {
        return new LeaversService(() -> leavers, new QueryParameterParser(), new Paginator(),
                                  Mappers.getMapper(LeaversMapper.class));
    }

    private final LeaversService many = service(MANY);

    @Test
    void theFilterIsInclusiveOnLeftOn() {
        LeaverApiResponse response = many.search("2024-01-10", null, "100");

        // Days 0 to 8 hold 27 leavers; the three who left on 2024-01-10 are included (EC-001).
        assertThat(response.pagination().results()).isEqualTo(60 - 27);
        assertThat(response.results()).extracting(LeaverResponse::leftOn)
                .allMatch(date -> !date.isBefore(LocalDate.parse("2024-01-10")))
                .contains(LocalDate.parse("2024-01-10"));
    }

    @Test
    void theRepositoryOrderIsKept() {
        assertThat(many.search("2000-01-01", null, "100").results()).extracting(LeaverResponse::id)
                .containsExactlyElementsOf(MANY.stream().map(LeaverRecord::getId).toList());
    }

    @Test
    void lastUpdatedPlaysNoPartInTheFilter() {
        // Every last_updated is 400 days after left_on, so all 60 last changed after 2025-01-01, but none left then.
        assertThat(many.search("2025-01-01", null, null).pagination().results()).isZero();
    }

    @Test
    void noMatchGivesAnEmptyPageWithNoPages() {
        LeaverApiResponse response = many.search("2999-01-01", null, null);

        assertThat(response.results()).isEmpty();
        assertThat(response.pagination()).isEqualTo(new PaginationResponse(0, 0, 1, 50, false));
    }

    @Test
    void anEmptyDatasetGivesAnEmptyPage() {
        assertThat(service(List.of()).search("2000-01-01", null, null).pagination())
                .isEqualTo(new PaginationResponse(0, 0, 1, 50, false));
    }

    @Test
    void leftSinceIsRequired() {
        assertThatThrownBy(() -> many.search(null, null, null)).isInstanceOf(InvalidQueryParameterException.class)
                .hasMessage(LEFT_SINCE_REQUIRED);
        assertThatThrownBy(() -> many.search("", null, null)).hasMessage(LEFT_SINCE_REQUIRED);
    }

    @Test
    void leftSinceMustBeADate() {
        assertThatThrownBy(() -> many.search("2025-06-01T00:00:00Z", null, null)).hasMessage(LEFT_SINCE_INVALID);
        assertThatThrownBy(() -> many.search("2025-02-30", null, null)).hasMessage(LEFT_SINCE_INVALID);
    }

    @Test
    void parametersAreCheckedLeftSinceThenPageThenPerPage() {
        assertThatThrownBy(() -> many.search("x", "0", "0")).hasMessage(LEFT_SINCE_INVALID);
        assertThatThrownBy(() -> many.search("2000-01-01", "0", "0")).hasMessage(PAGE_INVALID);
        assertThatThrownBy(() -> many.search("2000-01-01", "1", "0"))
                .hasMessage("per_page must be a positive whole number.");
    }

    // US2: paging (FR-013, FR-017, FR-018).

    @Test
    void defaultsAreTheFirstPageOfFifty() {
        LeaverApiResponse response = many.search("2000-01-01", null, null);

        assertThat(response.results()).hasSize(50);
        assertThat(response.pagination()).isEqualTo(new PaginationResponse(60, 2, 1, 50, true));
    }

    @Test
    void theLastPageHoldsTheRest() {
        LeaverApiResponse response = many.search("2000-01-01", "2", null);

        assertThat(response.results()).extracting(LeaverResponse::id)
                .containsExactlyElementsOf(MANY.subList(50, 60).stream().map(LeaverRecord::getId).toList());
        assertThat(response.pagination()).isEqualTo(new PaginationResponse(60, 2, 2, 50, false));
    }

    @Test
    void anyPagePastTheLastIsEmptyWithTheSameBlock() {
        LeaverApiResponse response = many.search("2000-01-01", "3", null);

        assertThat(response.results()).isEmpty();
        assertThat(response.pagination()).isEqualTo(new PaginationResponse(60, 2, 3, 50, false));
    }

    @Test
    void anyPageSizeAboveTheMatchesPutsThemAllOnPageOne() {
        assertThat(many.search("2000-01-01", null, "61").pagination())
                .isEqualTo(new PaginationResponse(60, 1, 1, 61, false));
    }

    @Test
    void leadingZerosAreAllowed() {
        assertThat(many.search("2000-01-01", "002", "007")).isEqualTo(many.search("2000-01-01", "2", "7"));
    }

    @Test
    void theLargestPageAndPageSizeAreAccepted() {
        LeaverApiResponse farPage = many.search("2000-01-01", "9223372036854775807", null);
        assertThat(farPage.results()).isEmpty();
        assertThat(farPage.pagination().currentPage()).isEqualTo(Long.MAX_VALUE);

        LeaverApiResponse hugePage = many.search("2000-01-01", null, "9223372036854775807");
        assertThat(hugePage.results()).hasSize(60);
        assertThat(hugePage.pagination().pages()).isEqualTo(1);
    }

    static LeaverRecord leaver(String id, LocalDate leftOn) {
        return LeaverRecord.builder().id(id).perId(800001L).personalCode("8100001").leaver(true).leftOn(leftOn)
                .lastUpdated(leftOn.plusDays(400)).build();
    }
}
