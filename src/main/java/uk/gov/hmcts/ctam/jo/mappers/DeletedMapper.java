package uk.gov.hmcts.ctam.jo.mappers;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import uk.gov.hmcts.ctam.jo.domain.DeletedResponse;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;

/**
 * Maps a stored deleted record to its response (018 FR-021). The two carry the same four fields, so every one is
 * copied; an unmapped response field fails the build.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface DeletedMapper {

    DeletedResponse toResponse(DeletedRecord deletedRecord);
}
