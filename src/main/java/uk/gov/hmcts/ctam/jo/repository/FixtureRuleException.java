package uk.gov.hmcts.ctam.jo.repository;

/**
 * A broken fixture rule, found while a fixture is loaded at start-up. Its message names the rule and the record; the
 * repository that loads the fixture adds the fixture's resource name and stops start-up (013 FR-046, 017 FR-036).
 */
final class FixtureRuleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    FixtureRuleException(String message) {
        super(message);
    }
}
