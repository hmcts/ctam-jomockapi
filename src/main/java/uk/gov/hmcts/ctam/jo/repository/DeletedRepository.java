package uk.gov.hmcts.ctam.jo.repository;

import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;

import java.util.List;

/**
 * The deleted-records dataset (018 FR-030).
 */
public interface DeletedRepository {

    /**
     * Every deleted record, ordered by ascending deleted_on, then ascending personal_code compared as text (FR-012,
     * EC-011). The list can't be changed.
     */
    List<DeletedRecord> findAll();
}
