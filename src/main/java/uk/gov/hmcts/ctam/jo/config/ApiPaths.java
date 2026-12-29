package uk.gov.hmcts.ctam.jo.config;

/**
 * Route paths shared by the controllers that serve them and the filters, interceptor and OpenAPI customiser
 * that attach to them. Declared once here so renaming a route moves everything attached to it, and so the
 * filters don't depend on the controllers package.
 */
public final class ApiPaths {

    /**
     * The platform health check, at the path the HMCTS Jenkins pipeline calls after every deploy (its library
     * hard-codes {@code /health}; 014 research R-15). From 016 the management framework serves it, answering
     * {@code {"status":"UP"}} (016 research R-3). It is outside {@code /api/}, so it is unauthenticated, and the
     * correlation-ID filter exempts it.
     */
    public static final String PLATFORM_HEALTH = "/health";

    /**
     * Liveness: whether the application is running correctly. Served by the management framework (016 FR-020),
     * unauthenticated and exempt from correlation IDs.
     */
    public static final String HEALTH_LIVENESS = "/health/liveness";

    /**
     * Readiness: whether the application is accepting traffic. Served by the management framework (016 FR-020),
     * unauthenticated and exempt from correlation IDs.
     */
    public static final String HEALTH_READINESS = "/health/readiness";

    /**
     * Build and git details recorded in the jar. Served by the management framework (016 FR-001), unauthenticated
     * and exempt from correlation IDs.
     */
    public static final String INFO = "/info";

    /**
     * Prometheus metrics, at the HMCTS {@code java} chart's default path. Served by the management framework
     * (016 FR-004), unauthenticated and exempt from correlation IDs.
     */
    public static final String PROMETHEUS = "/prometheus";

    /**
     * The reference-data route prefix, for both the collection and the single-record route.
     */
    public static final String REFERENCE_DATA = "/api/v1/reference_data";

    /**
     * The People route prefix: the search ({@code /api/v1/people}) and the single route ({@code /api/v1/people/{id}}).
     */
    public static final String PEOPLE = "/api/v1/people";

    /**
     * The leavers search (017 FR-001). One exact path: it has no sub-routes.
     */
    public static final String LEAVERS = "/api/v1/leavers";

    /**
     * The deleted-records search (018 FR-001). One exact path: it has no sub-routes.
     */
    public static final String DELETED = "/api/v1/deleted";

    private ApiPaths() {
    }
}
