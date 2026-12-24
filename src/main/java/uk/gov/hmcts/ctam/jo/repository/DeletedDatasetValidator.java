package uk.gov.hmcts.ctam.jo.repository;

import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;
import uk.gov.hmcts.ctam.jo.repository.FixtureShape.Key;
import uk.gov.hmcts.ctam.jo.repository.FixtureShape.Kind;
import uk.gov.hmcts.ctam.jo.util.StrictFormats;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The start-up rules for any deleted-records fixture (018 FR-036, data-model.md § 4, D-2 to D-7; D-1 is the shared
 * array reader). Records are checked in fixture order and each record's rules in table order, so the first failure is
 * the same on every start (Principle V). A record has no id, so the message names its personal_code, or its position
 * when the personal_code is missing or malformed (research R2). Codes are compared as exact text (EC-011). The coverage
 * rules of the default dataset (FR-031, FR-035) are not checked here.
 */
final class DeletedDatasetValidator {

    private static final String PERSONAL_CODE = "personal_code";

    private static final Map<String, Key> DELETED_KEYS = FixtureShape.keys(
            PERSONAL_CODE, Kind.STRING, false,
            "deleted", Kind.BOOLEAN, false,
            "deleted_on", Kind.DATE, false,
            "last_updated", Kind.DATE, false);

    private final Set<String> personalCodes = new HashSet<>();

    private final Set<String> officeHolderCodes;

    private final Set<String> leaverCodes;

    /**
     * A validator for one fixture load, against the personal codes of the configured office holders and leavers (D-7).
     * It remembers the codes it has seen, so each record is checked against the ones before it (D-4).
     */
    DeletedDatasetValidator(Set<String> officeHolderCodes, Set<String> leaverCodes) {
        this.officeHolderCodes = Set.copyOf(officeHolderCodes);
        this.leaverCodes = Set.copyOf(leaverCodes);
    }

    /**
     * D-2 and D-3, on the record's JSON: an object whose personal_code is a string of ASCII digits, with exactly the
     * four keys, each present, non-null and of its kind. Run before binding, since a bound record can't tell a missing
     * key from a null one.
     */
    void checkShape(JsonNode node, int position) {
        if (!node.isObject()) {
            throw atPosition(position, "must be a JSON object");
        }
        JsonNode code = node.get(PERSONAL_CODE);
        if (code == null || !code.isString() || !StrictFormats.isDigits(code.asString())) {
            throw atPosition(position, "personal_code must be digits only");
        }
        String owner = code.asString();
        FixtureShape.checkKeys(node, DELETED_KEYS, "", rule -> forRecord(owner, rule));
    }

    /**
     * D-4 to D-7, in table order, for one bound record whose shape {@link #checkShape} has accepted: a unique
     * personal_code, deleted true, last_updated on or after deleted_on, then the clash check.
     */
    void checkRecord(DeletedRecord deletedRecord) {
        String code = deletedRecord.getPersonalCode();
        if (!personalCodes.add(code)) {
            throw forRecord(code, "duplicate personal_code");
        }
        if (!deletedRecord.getDeleted()) {
            throw forRecord(code, "deleted must be true");
        }
        if (deletedRecord.getLastUpdated().isBefore(deletedRecord.getDeletedOn())) {
            throw forRecord(code, "last_updated must be on or after deleted_on");
        }
        checkNotAnOfficeHolderOrLeaver(code);
    }

    /**
     * D-7: deleted people, office holders and leavers are different people (FR-034), so no personal_code is shared.
     * Office holders are checked first.
     */
    private void checkNotAnOfficeHolderOrLeaver(String code) {
        if (officeHolderCodes.contains(code)) {
            throw forRecord(code, "personal_code " + code + " is also an office holder's");
        }
        if (leaverCodes.contains(code)) {
            throw forRecord(code, "personal_code " + code + " is also a leaver's");
        }
    }

    static FixtureRuleException forRecord(String personalCode, String rule) {
        return new FixtureRuleException(rule + " (deleted record " + personalCode + ")");
    }

    static FixtureRuleException atPosition(int position, String rule) {
        return new FixtureRuleException(rule + " (record at position " + position + ")");
    }
}
