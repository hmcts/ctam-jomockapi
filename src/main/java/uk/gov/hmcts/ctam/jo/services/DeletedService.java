package uk.gov.hmcts.ctam.jo.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ctam.jo.domain.DeletedApiResponse;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;
import uk.gov.hmcts.ctam.jo.mappers.DeletedMapper;
import uk.gov.hmcts.ctam.jo.repository.DeletedRepository;

import java.time.LocalDate;
import java.util.List;

/**
 * Serves the deleted-records search (018 FR-001, research R6): parse the parameters in the contract's order, filter,
 * page, map. The controller passes every parameter through as the raw string, so every check and its message happens
 * here, in the order of EC-009. The clock is never read (FR-014).
 */
@Service
@RequiredArgsConstructor
public class DeletedService {

    /**
     * The search's date parameter.
     */
    public static final String DELETED_SINCE = "deleted_since";

    public static final String PAGE = "page";

    public static final String PER_PAGE = "per_page";

    private final DeletedRepository repository;

    private final QueryParameterParser parameters;

    private final Paginator paginator;

    private final DeletedMapper mapper;

    /**
     * One page of the records whose deleted_on is on or after {@code deletedSince} (FR-011), by deleted_on, then
     * personal_code (FR-012). Parameters are checked in the contract's order: deleted_since, page, per_page.
     * last_updated plays no part (EC-007).
     */
    public DeletedApiResponse search(String deletedSince, String page, String perPage) {
        LocalDate since = parameters.requiredDate(DELETED_SINCE, deletedSince);
        long pageNumber = parameters.positiveWholeNumber(PAGE, page, PageRequest.DEFAULT_PAGE);
        long pageSize = parameters.positiveWholeNumber(PER_PAGE, perPage, PageRequest.DEFAULT_PER_PAGE);

        List<DeletedRecord> matches = repository.findAll().stream()
                .filter(deletedRecord -> !deletedRecord.getDeletedOn().isBefore(since))
                .toList();
        Page<DeletedRecord> result = paginator.paginate(matches, new PageRequest(pageNumber, pageSize));
        return new DeletedApiResponse(result.results().stream().map(mapper::toResponse).toList(),
                                      result.pagination());
    }
}
