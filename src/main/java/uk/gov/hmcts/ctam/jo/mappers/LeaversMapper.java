package uk.gov.hmcts.ctam.jo.mappers;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import uk.gov.hmcts.ctam.jo.domain.LeaverResponse;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;

/**
 * Maps a stored leaver to its response (017 FR-021). The two carry the same six fields, so every one is copied; an
 * unmapped response field fails the build.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface LeaversMapper {

    LeaverResponse toResponse(LeaverRecord record);
}
