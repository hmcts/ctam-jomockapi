package uk.gov.hmcts.ctam.jo.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.time.LocalDate;

/**
 * One deleted record as stored in the deleted-records fixture (018 data-model.md § 2). It refers to no other data, so
 * the repository holds these records directly. It has no id: personal_code is its only identifier (research R2).
 * Boxed types, so a missing value can't pass as false; whether a key may be missing or null is checked on the JSON
 * before binding.
 */
@Value
@Builder
@Jacksonized
@JsonIgnoreProperties(ignoreUnknown = false)
public class DeletedRecord {

    @JsonProperty("personal_code")
    String personalCode;

    @JsonProperty("deleted")
    Boolean deleted;

    @JsonProperty("deleted_on")
    LocalDate deletedOn;

    @JsonProperty("last_updated")
    LocalDate lastUpdated;
}
