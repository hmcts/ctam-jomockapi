package uk.gov.hmcts.ctam.jo.repository;

import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;

import java.util.List;

/**
 * The leavers dataset (017 FR-030).
 */
public interface LeaversRepository {

    /**
     * Every leaver, ordered by ascending left_on, then ascending id (FR-012). The list can't be changed.
     */
    List<LeaverRecord> findAll();
}
