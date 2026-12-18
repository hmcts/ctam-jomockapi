package uk.gov.hmcts.ctam.jo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * The leavers search response: one page of leavers and the pagination block (017 FR-017, the E-Links
 * {@code LeaverApiResponse}).
 *
 * @param results    the leavers on this page, by left_on, then id
 * @param pagination where this page sits in the whole result set
 */
@Schema(description = "One page of the leavers who left on or after left_since.")
@JsonPropertyOrder({"results", "pagination"})
public record LeaverApiResponse(
        @Schema(description = "The leavers on this page, by ascending left_on, then id.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("results")
        List<LeaverResponse> results,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("pagination")
        PaginationResponse pagination) {
}
