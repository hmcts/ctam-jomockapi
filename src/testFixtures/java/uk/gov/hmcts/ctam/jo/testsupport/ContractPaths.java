package uk.gov.hmcts.ctam.jo.testsupport;

/**
 * Routes typed from contracts/reference-data-api.md and 013's contracts/people-api.md. Tests call these, never main
 * code's own route constants, so a renamed route fails the build instead of changing the contract without anyone
 * noticing.
 */
public final class ContractPaths {

    public static final String APPOINTMENT_TITLES = "/api/v1/reference_data/appointment_titles";

    public static final String BASE_LOCATIONS = "/api/v1/reference_data/base_locations";

    public static final String CONTRACT_TYPES = "/api/v1/reference_data/contract_types";

    public static final String GENDERS = "/api/v1/reference_data/genders";
    public static final String JUDICIARY_ROLES = "/api/v1/reference_data/judiciary_roles";

    public static final String LOCATIONS = "/api/v1/reference_data/locations";

    public static final String LOCATION_TYPES = "/api/v1/reference_data/location_types";

    public static final String JURISDICTIONS = "/api/v1/reference_data/jurisdictions";

    public static final String TICKETS = "/api/v1/reference_data/tickets";

    public static final String TICKET_CATEGORIES = "/api/v1/reference_data/ticket_categories";

    public static final String TICKET_CATEGORY_TYPES = "/api/v1/reference_data/ticket_category_types";

    /**
     * The People search route; the single route is this plus {@code /{id}} (013 contracts/people-api.md).
     */
    public static final String PEOPLE = "/api/v1/people";

    /**
     * The leavers search route (017 contracts/leavers-api.md).
     */
    public static final String LEAVERS = "/api/v1/leavers";

    /**
     * The deleted-records search route (018 contracts/deleted-api.md).
     */
    public static final String DELETED = "/api/v1/deleted";

    private ContractPaths() {
    }
}
