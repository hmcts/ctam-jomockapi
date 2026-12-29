package uk.gov.hmcts.ctam.jo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/**
 * One deleted record (018 spec Records, the E-Links {@code DeletedResponse}): four fields, all required, none null, in
 * the contract's order. There is no id and no per_id.
 *
 * @param personalCode the person's personal code, in digits; the record's only identifier
 * @param deleted      always true
 * @param deletedOn    the date the record was deleted; filtered by deleted_since
 * @param lastUpdated  when the record last changed; on or after deletedOn
 */
@Schema(description = "A judicial office holder whose record has been deleted.")
@JsonPropertyOrder({"personal_code", "deleted", "deleted_on", "last_updated"})
public record DeletedResponse(
        @Schema(description = "The person's personal code, in digits; the record's only identifier.",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "7100001")
        @JsonProperty("personal_code")
        String personalCode,

        @Schema(description = "Always true.", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        @JsonProperty("deleted")
        boolean deleted,

        @Schema(description = "The date the record was deleted; filtered by deleted_since.", format = "date",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "2023-03-31")
        @JsonProperty("deleted_on")
        LocalDate deletedOn,

        @Schema(description = "When the record last changed; on or after deleted_on.", format = "date",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "2023-04-14")
        @JsonProperty("last_updated")
        LocalDate lastUpdated) {
}
