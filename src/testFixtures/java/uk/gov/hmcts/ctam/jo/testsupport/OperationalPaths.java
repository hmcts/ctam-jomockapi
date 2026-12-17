package uk.gov.hmcts.ctam.jo.testsupport;

import java.util.List;

/**
 * The management paths that must stay unreachable, from specs/016-platform-info-metrics/contracts/
 * operational-endpoints.md § Blocked paths (016 FR-011, FR-024, AC-010, AC-015), shared by the integration,
 * functional and smoke suites. Each must return the service's ordinary {@code 404}.
 */
public final class OperationalPaths {

    /**
     * Every other management endpoint, at the root and under {@code /actuator}, plus paths below the served ones
     * and the root itself, where no management index may appear.
     */
    public static final List<String> BLOCKED = List.of(
            "/", "/actuator", "/actuator/health", "/actuator/info", "/actuator/prometheus", "/env", "/beans",
            "/configprops", "/heapdump", "/threaddump", "/loggers", "/mappings", "/metrics", "/scheduledtasks",
            "/caches", "/conditions", "/sbom", "/startup", "/shutdown", "/httpexchanges", "/logfile",
            "/info/anything", "/prometheus/anything", "/health/anything", "/health/diskSpace", "/health/ping");

    private OperationalPaths() {
    }
}
