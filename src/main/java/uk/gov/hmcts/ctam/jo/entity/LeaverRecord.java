package uk.gov.hmcts.ctam.jo.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.time.LocalDate;

/**
 * One leaver as stored in the leavers fixture (017 data-model.md § 2). A leaver refers to no other data, so the
 * repository holds these records directly. Boxed types, so a missing value can't pass as zero or false; whether a key
 * may be missing or null is checked on the JSON before binding.
 */
@Value
@Builder
@Jacksonized
@JsonIgnoreProperties(ignoreUnknown = false)
public class LeaverRecord {

    @JsonProperty("id")
    String id;

    @JsonProperty("per_id")
    Long perId;

    @JsonProperty("personal_code")
    String personalCode;

    @JsonProperty("leaver")
    Boolean leaver;

    @JsonProperty("left_on")
    LocalDate leftOn;

    @JsonProperty("last_updated")
    LocalDate lastUpdated;
}
