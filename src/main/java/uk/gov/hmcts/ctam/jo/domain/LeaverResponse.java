package uk.gov.hmcts.ctam.jo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/**
 * One leaver (017 spec Records, the E-Links {@code LeaverResponse}): six fields, all required, none null, in the
 * contract's order.
 *
 * @param id           the leaver's id, a lower-case UUID
 * @param perId        the leaver's personnel id
 * @param personalCode the leaver's personal code, in digits
 * @param leaver       always true
 * @param leftOn       the date the leaver left; filtered by left_since
 * @param lastUpdated  when the record last changed; on or after leftOn
 */
@Schema(description = "A judicial office holder who has left.")
@JsonPropertyOrder({"id", "per_id", "personal_code", "leaver", "left_on", "last_updated"})
public record LeaverResponse(
        @Schema(description = "The leaver's id, in lower case.", format = "uuid",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "3f0c2a9e-5b7d-4c1e-9a2f-6d8b0e4c7a13")
        @JsonProperty("id")
        String id,

        @Schema(description = "The leaver's personnel id.", format = "int64",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "800001")
        @JsonProperty("per_id")
        long perId,

        @Schema(description = "The leaver's personal code, in digits.", requiredMode = Schema.RequiredMode.REQUIRED,
                example = "8100001")
        @JsonProperty("personal_code")
        String personalCode,

        @Schema(description = "Always true.", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        @JsonProperty("leaver")
        boolean leaver,

        @Schema(description = "The date the person left; filtered by left_since.", format = "date",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "2023-03-31")
        @JsonProperty("left_on")
        LocalDate leftOn,

        @Schema(description = "When the record last changed; on or after left_on.", format = "date",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "2023-04-14")
        @JsonProperty("last_updated")
        LocalDate lastUpdated) {
}
