package uk.gov.hmcts.ctam.jo.services;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.ctam.jo.domain.DeletedApiResponse;
import uk.gov.hmcts.ctam.jo.domain.DeletedResponse;
import uk.gov.hmcts.ctam.jo.domain.PaginationResponse;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;
import uk.gov.hmcts.ctam.jo.exceptions.InvalidQueryParameterException;
import uk.gov.hmcts.ctam.jo.mappers.DeletedMapper;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.DELETED_SINCE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.DELETED_SINCE_REQUIRED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.PAGE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.PER_PAGE_INVALID;

/**
 * The deleted-records service with real parsing, paging and mapping over a stubbed repository (018 US1, US2, US4).
 * The repository holds the order (FR-012); the service keeps it.
 */
class DeletedServiceTest {

    /**
     * 60 records, three per day from 2024-01-01, held in the repository's order. Each record last changed 400 days
     * after its deletion, so a filter on last_updated would give different counts (EC-007).
     */
    static final List<DeletedRecord> MANY = IntStream.range(0, 60)
            .mapToObj(index -> deleted(String.valueOf(7100001 + 7 * (59 - index)),
                                       LocalDate.parse("2024-01-01").plusDays(index / 3)))
            .sorted(Comparator.comparing(DeletedRecord::getDeletedOn).thenComparing(DeletedRecord::getPersonalCode))
            .toList();

    static DeletedService service(List<DeletedRecord> records) {
        return new DeletedService(() -> records, new QueryParameterParser(), new Paginator(),
                                  Mappers.getMapper(DeletedMapper.class));
    }

    private final DeletedService many = service(MANY);

    @Test
    void theFilterIsInclusiveOnDeletedOn() {
        DeletedApiResponse response = many.search("2024-01-10", null, "100");

        // Days 0 to 8 hold 27 records; the three deleted on 2024-01-10 are included (EC-001).
        assertThat(response.pagination().results()).isEqualTo(60 - 27);
        assertThat(response.results()).extracting(DeletedResponse::deletedOn)
                .allMatch(date -> !date.isBefore(LocalDate.parse("2024-01-10")))
                .contains(LocalDate.parse("2024-01-10"));
    }

    @Test
    void theRepositoryOrderIsKept() {
        assertThat(many.search("2000-01-01", null, "100").results()).extracting(DeletedResponse::personalCode)
                .containsExactlyElementsOf(MANY.stream().map(DeletedRecord::getPersonalCode).toList());
    }

    @Test
    void lastUpdatedPlaysNoPartInTheFilter() {
        // Every last_updated is 400 days after deleted_on, so all 60 last changed after 2025-01-01, but none was
        // deleted then.
        assertThat(many.search("2025-01-01", null, null).pagination().results()).isZero();
    }

    @Test
    void noMatchGivesAnEmptyPageWithNoPages() {
        DeletedApiResponse response = many.search("2999-01-01", null, null);

        assertThat(response.results()).isEmpty();
        assertThat(response.pagination()).isEqualTo(new PaginationResponse(0, 0, 1, 50, false));
    }

    @Test
    void anEmptyDatasetGivesAnEmptyPage() {
        assertThat(service(List.of()).search("2000-01-01", null, null).pagination())
                .isEqualTo(new PaginationResponse(0, 0, 1, 50, false));
    }

    @Test
    void deletedSinceIsRequired() {
        assertThatThrownBy(() -> many.search(null, null, null)).isInstanceOf(InvalidQueryParameterException.class)
                .hasMessage(DELETED_SINCE_REQUIRED);
        assertThatThrownBy(() -> many.search("", null, null)).hasMessage(DELETED_SINCE_REQUIRED);
    }

    @Test
    void deletedSinceMustBeADate() {
        assertThatThrownBy(() -> many.search("2025-06-01T00:00:00Z", null, null)).hasMessage(DELETED_SINCE_INVALID);
        assertThatThrownBy(() -> many.search("2025-02-30", null, null)).hasMessage(DELETED_SINCE_INVALID);
    }

    @Test
    void parametersAreCheckedDeletedSinceThenPageThenPerPage() {
        assertThatThrownBy(() -> many.search("x", "0", "0")).hasMessage(DELETED_SINCE_INVALID);
        assertThatThrownBy(() -> many.search("2000-01-01", "0", "0")).hasMessage(PAGE_INVALID);
        assertThatThrownBy(() -> many.search("2000-01-01", "1", "0")).hasMessage(PER_PAGE_INVALID);
    }

    // US2: paging (FR-013, FR-017, FR-018).

    @Test
    void defaultsAreTheFirstPageOfFifty() {
        DeletedApiResponse response = many.search("2000-01-01", null, null);

        assertThat(response.results()).hasSize(50);
        assertThat(response.pagination()).isEqualTo(new PaginationResponse(60, 2, 1, 50, true));
    }

    @Test
    void theLastPageHoldsTheRest() {
        DeletedApiResponse response = many.search("2000-01-01", "2", null);

        assertThat(response.results()).extracting(DeletedResponse::personalCode)
                .containsExactlyElementsOf(MANY.subList(50, 60).stream().map(DeletedRecord::getPersonalCode).toList());
        assertThat(response.pagination()).isEqualTo(new PaginationResponse(60, 2, 2, 50, false));
    }

    @Test
    void anyPagePastTheLastIsEmptyWithTheSameBlock() {
        DeletedApiResponse response = many.search("2000-01-01", "3", null);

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
        DeletedApiResponse farPage = many.search("2000-01-01", "9223372036854775807", null);
        assertThat(farPage.results()).isEmpty();
        assertThat(farPage.pagination().currentPage()).isEqualTo(Long.MAX_VALUE);

        DeletedApiResponse hugePage = many.search("2000-01-01", null, "9223372036854775807");
        assertThat(hugePage.results()).hasSize(60);
        assertThat(hugePage.pagination().pages()).isEqualTo(1);
    }

    static DeletedRecord deleted(String personalCode, LocalDate deletedOn) {
        return DeletedRecord.builder().personalCode(personalCode).deleted(true).deletedOn(deletedOn)
                .lastUpdated(deletedOn.plusDays(400)).build();
    }
}
