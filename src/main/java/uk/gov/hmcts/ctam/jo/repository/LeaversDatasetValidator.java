package uk.gov.hmcts.ctam.jo.repository;

import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;
import uk.gov.hmcts.ctam.jo.entity.OfficeHolder;
import uk.gov.hmcts.ctam.jo.repository.FixtureShape.Key;
import uk.gov.hmcts.ctam.jo.repository.FixtureShape.Kind;
import uk.gov.hmcts.ctam.jo.util.StrictFormats;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The start-up rules for any leavers fixture (017 FR-036, data-model.md § 4, L-2 to L-8; L-1 is the shared array
 * reader). Records are checked in fixture order and each record's rules in table order, so the first failure is the
 * same on every start (Principle V). It names the rule and the leaver's id, or the record's position when its id is
 * missing or malformed. The coverage rules of the default dataset (FR-031, FR-035) are not checked here.
 */
final class LeaversDatasetValidator {

    private static final Map<String, Key> LEAVER_KEYS = FixtureShape.keys(
            "id", Kind.STRING, false,
            "per_id", Kind.INTEGER, false,
            "personal_code", Kind.STRING, false,
            "leaver", Kind.BOOLEAN, false,
            "left_on", Kind.DATE, false,
            "last_updated", Kind.DATE, false);

    private final Set<String> ids = new HashSet<>();

    private final Set<Long> perIds = new HashSet<>();

    private final Set<String> personalCodes = new HashSet<>();

    private final Set<String> officeHolderIds;

    private final Set<Long> officeHolderPerIds;

    private final Set<String> officeHolderPersonalCodes;

    /**
     * A validator for one fixture load, against the configured office holders (L-8). It remembers the identifiers it
     * has seen, so each record is checked against the ones before it (L-5).
     */
    LeaversDatasetValidator(List<OfficeHolder> officeHolders) {
        this.officeHolderIds = officeHolders.stream().map(OfficeHolder::getId).collect(Collectors.toSet());
        this.officeHolderPerIds = officeHolders.stream().map(OfficeHolder::getPerId).collect(Collectors.toSet());
        this.officeHolderPersonalCodes =
                officeHolders.stream().map(OfficeHolder::getPersonalCode).collect(Collectors.toSet());
    }

    /**
     * L-2 and L-3, on the record's JSON: an object with a lower-case UUID id and exactly the six keys, each present,
     * non-null and of its kind. Run before binding, since a bound record can't tell a missing key from a null one.
     */
    void checkShape(JsonNode record, int position) {
        if (!record.isObject()) {
            throw atPosition(position, "must be a JSON object");
        }
        JsonNode id = record.get("id");
        if (id == null || !id.isString() || !StrictFormats.isLowerCaseUuid(id.asString())) {
            throw atPosition(position, "id must be a lower-case UUID");
        }
        String owner = id.asString();
        FixtureShape.checkKeys(record, LEAVER_KEYS, "", rule -> forLeaver(owner, rule));
    }

    /**
     * The rules for one bound record whose shape {@link #checkShape} has accepted.
     */
    void checkRecord(LeaverRecord record) {
        String id = record.getId();
        checkIdentifiers(record, id);
        checkUnique(record, id);
        if (!record.getLeaver()) {
            throw forLeaver(id, "leaver must be true");
        }
        if (record.getLastUpdated().isBefore(record.getLeftOn())) {
            throw forLeaver(id, "last_updated must be on or after left_on");
        }
        checkNotAnOfficeHolder(record, id);
    }

    /**
     * L-4: per_id is positive and personal_code is one or more ASCII digits.
     */
    private static void checkIdentifiers(LeaverRecord record, String id) {
        if (record.getPerId() <= 0) {
            throw forLeaver(id, "per_id must be greater than 0");
        }
        if (!StrictFormats.isDigits(record.getPersonalCode())) {
            throw forLeaver(id, "personal_code must be digits only");
        }
    }

    /**
     * L-5: id, per_id and personal_code are each unique within the fixture.
     */
    private void checkUnique(LeaverRecord record, String id) {
        if (!ids.add(id)) {
            throw forLeaver(id, "duplicate id");
        }
        if (!perIds.add(record.getPerId())) {
            throw forLeaver(id, "duplicate per_id");
        }
        if (!personalCodes.add(record.getPersonalCode())) {
            throw forLeaver(id, "duplicate personal_code");
        }
    }

    /**
     * L-8: leavers and office holders are different people (FR-034), so no identifier is shared.
     */
    private void checkNotAnOfficeHolder(LeaverRecord record, String id) {
        if (officeHolderIds.contains(id)) {
            throw forLeaver(id, "id " + id + " is also an office holder's");
        }
        if (officeHolderPerIds.contains(record.getPerId())) {
            throw forLeaver(id, "per_id " + record.getPerId() + " is also an office holder's");
        }
        if (officeHolderPersonalCodes.contains(record.getPersonalCode())) {
            throw forLeaver(id, "personal_code " + record.getPersonalCode() + " is also an office holder's");
        }
    }

    static FixtureRuleException forLeaver(String id, String rule) {
        return new FixtureRuleException(rule + " (leaver " + id + ")");
    }

    static FixtureRuleException atPosition(int position, String rule) {
        return new FixtureRuleException(rule + " (record at position " + position + ")");
    }
}
