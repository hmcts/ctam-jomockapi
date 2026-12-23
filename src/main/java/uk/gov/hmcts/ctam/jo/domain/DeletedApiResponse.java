package uk.gov.hmcts.ctam.jo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * The deleted search response: one page of deleted records and the pagination block (018 FR-017, the E-Links
 * {@code DeletedApiResponse}).
 *
 * @param results    the deleted records on this page, by deleted_on, then personal_code
 * @param pagination where this page sits in the whole result set
 */
@Schema(description = "One page of the records deleted on or after deleted_since.")
@JsonPropertyOrder({"results", "pagination"})
public record DeletedApiResponse(
        @Schema(description = "The deleted records on this page, by ascending deleted_on, then personal_code.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("results")
        List<DeletedResponse> results,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("pagination")
        PaginationResponse pagination) {
}
