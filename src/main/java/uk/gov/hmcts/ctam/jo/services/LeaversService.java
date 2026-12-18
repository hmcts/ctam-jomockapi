package uk.gov.hmcts.ctam.jo.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ctam.jo.domain.LeaverApiResponse;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;
import uk.gov.hmcts.ctam.jo.mappers.LeaversMapper;
import uk.gov.hmcts.ctam.jo.repository.LeaversRepository;

import java.time.LocalDate;
import java.util.List;

/**
 * Serves the leavers search (017 FR-001, research R6): parse the parameters in the contract's order, filter, page,
 * map. The controller passes every parameter through as the raw string, so every check and its message happens here,
 * in the order of EC-009. The clock is never read (FR-014).
 */
@Service
@RequiredArgsConstructor
public class LeaversService {

    /**
     * The search's date parameter.
     */
    public static final String LEFT_SINCE = "left_since";

    public static final String PAGE = "page";

    public static final String PER_PAGE = "per_page";

    private final LeaversRepository repository;

    private final QueryParameterParser parameters;

    private final Paginator paginator;

    private final LeaversMapper mapper;

    /**
     * One page of the leavers whose left_on is on or after {@code leftSince} (FR-011), by left_on, then id (FR-012).
     * Parameters are checked in the contract's order: left_since, page, per_page. last_updated plays no part (EC-007).
     */
    public LeaverApiResponse search(String leftSince, String page, String perPage) {
        LocalDate since = parameters.requiredDate(LEFT_SINCE, leftSince);
        long pageNumber = parameters.positiveWholeNumber(PAGE, page, PageRequest.DEFAULT_PAGE);
        long pageSize = parameters.positiveWholeNumber(PER_PAGE, perPage, PageRequest.DEFAULT_PER_PAGE);

        List<LeaverRecord> matches = repository.findAll().stream()
                .filter(leaver -> !leaver.getLeftOn().isBefore(since))
                .toList();
        Page<LeaverRecord> result = paginator.paginate(matches, new PageRequest(pageNumber, pageSize));
        return new LeaverApiResponse(result.results().stream().map(mapper::toResponse).toList(),
                                     result.pagination());
    }
}
