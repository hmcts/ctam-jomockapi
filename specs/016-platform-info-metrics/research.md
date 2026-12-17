# Research: Platform health, info and Prometheus metrics endpoints (016)

All findings below were checked on 2026-12-15 against a throwaway prototype: this repository at `adb8316` with Spring
Boot 4.1.1's Actuator added, run with Java 25 and probed over HTTP. Nothing from the prototype was committed; its diff is
summarised where each decision needs it. Sources for HMCTS conventions are `hmcts/spring-boot-template`
(`src/main/resources/application.yaml`) and `hmcts/chart-java` (`java/values.yaml`), read on 2026-12-15.

## R-1 Libraries on Spring Boot 4.1.1

**Decision**: add `org.springframework.boot:spring-boot-starter-actuator` (implementation) and
`io.micrometer:micrometer-registry-prometheus` (runtimeOnly), both versions managed by Spring Boot, and regenerate
`gradle.lockfile` with `./gradlew dependencies --write-locks`.

**Findings**: In Spring Boot 4 the starter pulls the modular artifacts `spring-boot-actuator`,
`spring-boot-actuator-autoconfigure`, `spring-boot-health`, `spring-boot-micrometer-metrics` and
`spring-boot-micrometer-observation` (all 4.1.1), with `micrometer-core` and `micrometer-jakarta9` 1.17.1. The
Prometheus registry adds `micrometer-registry-prometheus` 1.17.1, the `io.prometheus:prometheus-metrics-*` 1.7.0
family and `HdrHistogram` 2.2.2. The prototype added 17 lockfile entries for `compileClasspath` and the runtime
classpaths; the real change must write locks for every configuration (the test suites extend `implementation`).

**Alternatives rejected**: a hand-rolled metrics endpoint (Principle XII: it would reimplement Micrometer badly, and
the spec asks for the standard Prometheus format); the older `simpleclient` registry (removed from Micrometer).

**Open check for implementation**: the new libraries must pass the OWASP scan (`./gradlew dependencyCheckAnalyze`,
not skipped) before the PR, and any accepted finding goes in `config/owasp/` with a reason (Principle XIII).

## R-2 Root layout, exposure and access

**Decision**:

```yaml
management:
  endpoints:
    access:
      default: none            # every endpoint off unless named below
    web:
      base-path: /             # HMCTS layout: /health, /info, /prometheus
      exposure:
        include: health, info, prometheus
  endpoint:
    health:  { access: read-only }
    info:    { access: read-only }
    prometheus: { access: read-only }
```

**Findings**: with this configuration the prototype served `/health`, `/info` and `/prometheus`, and returned the
service's ordinary `404` (shared `ErrorResponse`, correlation ID present) for `/actuator`, `/actuator/health`, `/env`,
`/metrics`, `/heapdump`, `/info/anything`, `/prometheus/x` and `/`. With the base path `/`, Spring Boot serves no
management index (discovery page), so `/` is unchanged (EC-011). `access.default: none` is belt and braces: even an
endpoint someone later adds to `exposure.include` stays off until its own `access` is set.

**Found in implementation (T012)**: an empty `exposure.include` is not "nothing". Spring Boot falls back to its default
exposure (`health`), and with `health`'s access `read-only` the framework took over `/health` (with `groups`) before
US4. Exposure is therefore not a safe off-switch. The exposure list is set to its final value
(`health, info, prometheus`) once, and each endpoint's `access` is the switch: `none` (the default) until its story
sets `read-only`. With every access `none`, `/health` is still the controller's `{"status":"ok"}` and the other
paths return the ordinary `404`.

**Alternatives rejected**: `/actuator` base path (the original description; superseded by the user's choice of the
HMCTS root layout); a separate management port (the chart, the probes and Jenkins all use 8080, and a second port
would need chart and ingress changes).

## R-3 `/health` moves from the controller to the framework

**Decision**: delete `HealthcheckController.platformHealth()`. Keep `ApiPaths.PLATFORM_HEALTH` (`/health`) as the
constant the filters and tests use. `/api/v1/healthcheck` stays on the hand-rolled controller. *Superseded 2026-12-16 by amendment 3: `HealthcheckController` and `/api/v1/healthcheck` were removed (D-9).*

**Findings**: with both the controller mapping and the framework endpoint on `/health`, the application started without
complaint and the framework's handler mapping won (it is ordered before the controllers), so the controller method was
silently dead code. Leaving it would be misleading and would keep its OpenAPI operation, so it must go. The Jenkins
library's post-deploy check accepts any status of 300 or below (014 research R-15), so `{"status":"UP"}` passes it.

## R-4 Health contributors, probes and the status-only body

**Decision**:

```yaml
management:
  endpoint:
    health:
      show-details: never
      show-components: never
      probes:
        enabled: true          # liveness and readiness groups at /health/liveness and /health/readiness
  health:
    defaults:
      enabled: false           # no diskSpace, ping or other default indicator (FR-021)
```

plus a `ResponseBodyAdvice` that replaces any `HealthDescriptor` body with the existing
`domain.HealthResponse(status)` record.

**Findings**:

- With default indicators off and probes on, `/health` aggregates only the liveness and readiness states, and
  `/health/diskSpace` and `/health/ping` no longer exist (FR-021, FR-024).
- Even with `show-components: never`, the root `/health` body is `{"groups":["liveness","readiness"],"status":"UP"}`:
  the group names are listed whenever groups exist. Spring Boot 4.1.1 has no property to hide them (its configuration
  metadata lists `access`, `cache.time-to-live`, `group`, `logging`, `probes.*`, `roles`, `show-components`,
  `show-details`, `status.*` and `validate-group-membership` only).
- A 20-line `@ControllerAdvice` implementing `ResponseBodyAdvice<Object>` that maps
  `org.springframework.boot.health.actuate.endpoint.HealthDescriptor` to `new HealthResponse(status.getCode())`
  produced exactly `{"status":"UP"}` for all three paths, in both `application/json` and the vendor type, and left
  `/info` and `/api/v1/healthcheck` untouched. The HTTP status (`503` for `OUT_OF_SERVICE` and `DOWN`) is set by the
  framework before the advice runs, so it is unaffected.

**Alternatives rejected**: accepting the `groups` field (contradicts FR-020, FR-022 and SC-008, which the user
agreed); a Jackson mix-in on the framework's endpoint mapper (more code, tied to the framework's internal mapper
set-up); hand-rolled liveness and readiness controllers (loses the framework's availability state, which is what makes
readiness go `OUT_OF_SERVICE` during shutdown).

**Placement**: the advice shapes HTTP responses, so it lives in `filters/` beside the interceptors
(`HealthStatusOnlyAdvice`), and reuses `domain/HealthResponse` (Principle III).

## R-5 Unknown paths under `/health/`

**Decision**: a `OncePerRequestFilter`, `UnknownHealthPathFilter` in `filters/`, that answers
`response.sendError(404)` for any path starting `/health/` other than `/health/liveness` and `/health/readiness`, so
the container's error dispatch renders the shared `ErrorResponse` through `JsonErrorController`. It runs after
`CorrelationIdFilter`, so these (non-exempt) responses carry a correlation ID and `traceId`.

**Findings**: the framework answered `GET /health/diskSpace` and `GET /health/anything` with `404` and an **empty
body** and no content type, which breaks Principle IX (every error response, framework-level ones included, uses the
shared shape). Spring MVC interceptors registered through `WebConfig` attach to the controllers' handler mapping only,
not to the framework's endpoint mapping, so a servlet filter is the place to catch it.

**Alternatives rejected**: an interceptor (does not see the endpoint mapping); leaving the empty 404 (Principle IX).

## R-6 Content type (FR-027)

**Decision**: declare an `EndpointMediaTypes` bean whose produced types are, in order, `application/json`, the
Actuator v3 vendor type and the v2 vendor type.

**Findings** (prototype, each cell `status content-type`):

| Accept | `/health`, `/health/readiness`, `/info` | `/prometheus` |
|---|---|---|
| none | `200 application/json` | `200 text/plain;version=0.0.4` |
| `*/*` | `200 application/json` | `200 text/plain;version=0.0.4` |
| `application/json` | `200 application/json` | `406` (shared shape) |
| `application/json, text/plain, */*` | `200 application/json` | `200 text/plain` |
| `application/vnd.spring-boot.actuator.v3+json` | `200` vendor type | `406` (shared shape) |
| `text/html` | `406` (shared shape) | `406` (shared shape) |

Without the bean, no `Accept` and `*/*` gave the vendor type, which would change `/health`'s content type. The
Prometheus endpoint negotiates its own formats (text 0.0.4, OpenMetrics, protobuf) and is unaffected by the bean.
`406` responses come from the existing `GlobalExceptionHandler`, so they already use the shared shape.

**Note**: browsers send `text/html,…,*/*;q=0.8`, which still matches `*/*`, so a browser shows the JSON.

## R-7 Build and git details for `/info` (FR-001 to FR-003, FR-026)

**Decision**: in `build.gradle`, `version = '0.0.1'`, `springBoot { buildInfo() }`, and the
`com.gorylenko.gradle-git-properties` plugin (2.5.4) with `gitProperties { failOnNoGitDirectory = false }`;
`management.info.git.mode: simple`.

**Findings**: the prototype's `/info` was

```json
{"git":{"branch":"016-platform-info-metrics","commit":{"id":"adb8316","time":"2026-12-14T14:40:14Z"}},
 "build":{"artifact":"ctam-jomockapi","name":"ctam-jomockapi","time":"2026-12-15T11:06:40.263Z","version":"0.0.1",
          "group":"uk.gov.hmcts.ctam.jo"}}
```

matching the agreed shape exactly. The plugin's `keys` setting limits `git.properties` to the four keys `/info` needs (`git.branch`, `git.commit.id`,
`git.commit.id.abbrev`, `git.commit.time`), so the jar and image carry no build user, host, commit message or remote
URL (FR-009; second code review, 2026-12-15). `build-info.properties` and `git.properties` are written into the jar at build
time (FR-002), so the Docker image, which copies only the jar, reports the build it contains. The plugin read the
repository through a git worktree without trouble. No other info contributor (`env`, `java`, `os`, `process`) is on by
default in Spring Boot 4, and none is enabled (FR-009).

**Jenkins**: Jenkins checks out a detached commit; the plugin falls back to the CI's branch variables, so a pull
request build is expected to report its Jenkins branch name (for example `PR-28`) and `master` builds `master`. The
first preview build confirms this; if it reports `HEAD`, set `gitProperties.branch` from `BRANCH_NAME`.

**Build time**: `build.time` changes each build, so `bootJar` is never up to date. That is accepted (the jar is built
once per pipeline run), and the time is what an operator needs.

## R-8 Metrics content and labels (FR-004 to FR-006, FR-010)

**Decision**: `management.metrics.tags.application: ${spring.application.name}`; no other metrics configuration.

**Findings**: after mixed traffic the prototype's `/prometheus` (55 metric families) included `jvm_memory_used_bytes`,
`jvm_gc_pause_seconds_*`, `jvm_threads_live_threads`, `process_cpu_usage`, `process_uptime_seconds` and
`http_server_requests_seconds_*`, every series labelled `application="ctam-jomockapi"`. HTTP request series were
labelled by route template (`/api/v1/people/{id}`, `/api/v1/reference_data/{attribute_name}`), never by the id sent.
Requests rejected by the authentication filter before routing were labelled `uri="UNKNOWN"`, and requests to paths
that match no route `uri="/**"`, so a scan of random paths adds no new series (EC-005, SC-006). Health probes were
labelled `/health` and `/health/**`.

**Kept as default**: requests to the operational endpoints themselves are counted (they are labelled by route and can
be filtered out), and no percentile histograms are published (DF-14 can add them with the scraper).

**Accepted behaviour**: `/prometheus` accepts the framework's optional `includedNames` and `format` query parameters.
They only filter or format the output, so they stay, and they are documented (R-10).

## R-9 Authentication and correlation IDs (FR-007, FR-008)

**Decision**: extend `CorrelationIdFilter`'s exemption set (a code constant) from `{HEALTHCHECK, PLATFORM_HEALTH}` to
also include `ApiPaths.HEALTH_LIVENESS`, `HEALTH_READINESS`, `INFO` and `PROMETHEUS`, new constants in `ApiPaths`. No
change to `BearerTokenAuthenticationFilter`.

**Findings**: the authentication filter protects only `/api/**`, so the root paths are already open (no `401` with
any `Authorization` header). The correlation filter stamped `X-Correlation-Id` on `/health/liveness`,
`/health/readiness`, `/info` and `/prometheus` in the prototype, so the exemption must be extended. Paths outside the
six keep their IDs, including `/health/anything` (R-5).

**Existing behaviour kept**: errors on exempt paths (for example `POST /health`, `405`) have `traceId: null`, as
`POST /health` and `POST /api/v1/healthcheck` do today. (Since amendment 3, D-9, the second path is gone.)

## R-10 OpenAPI (FR-016)

**Decision**: `springdoc.show-actuator: true`, plus an `OpenApiCustomizer` in `OpenApiConfig` that:

- adds `GET /health/liveness` and `GET /health/readiness` operations, which springdoc does not generate;
- gives the three health operations the `HealthResponse` schema, an `UP` example and a `503` response with
  `OUT_OF_SERVICE`/`DOWN` examples;
- gives `/info` a documented `BuildInfoResponse` schema (`build` and `git` objects) with an example, and `/prometheus`
  a `text/plain` description and example;
- replaces the generated `Actuator` tag with `Platform`, and gives each operation a summary, description and no
  security requirement.

**Findings**: with `show-actuator` the prototype's document gained `/health` (`health`), `/info` (`info`) and
`/prometheus` (`scrape`, with `format` and `includedNames` query parameters), tagged `Actuator`, with untyped `200`
bodies, and no liveness or readiness paths. The schema classes for the documentation are documentation-only records in
`domain/` (Principle VIII: typed, not `Map`).

## R-11 Error responses (Principle IX)

**Findings**: `404` for unknown management paths, `405` for `POST /health` and `POST /info` (`Allow: GET`), and `406`
for unacceptable `Accept` headers all used the shared `ErrorResponse` through the existing handler and
`JsonErrorController`. The only exception was the empty `404` under `/health/`, handled by R-5.

**Interpretation recorded**: a readiness or liveness `503` with `{"status":"OUT_OF_SERVICE"}` or `{"status":"DOWN"}`
is a health report, the body Principle II requires of health endpoints, not an error response. Principle IX's shared
error shape applies to errors; see the plan's Complexity Tracking.

## R-12 Availability states and shutdown (FR-023, AC-013, SC-007)

**Decision**: rely on Spring Boot's application availability: readiness is `ACCEPTING_TRAFFIC` once the application has
started and `REFUSING_TRAFFIC` when the context starts closing; liveness is `CORRECT` unless something publishes
`BROKEN`. The default status mapping gives `OUT_OF_SERVICE` and `DOWN` `503`. Graceful shutdown is Spring Boot's
default for the embedded server, so readiness reports `OUT_OF_SERVICE` while in-flight requests finish.

**Found in implementation (2026-12-15)**: during a real graceful shutdown (`SIGTERM` to the jar), the embedded Tomcat
stops accepting new connections at once: 40 consecutive `GET /health/readiness` requests sent after the signal were all
refused at the connection, and none got `503`. Readiness does switch to refusing traffic when the context closes, but
a probe on a new connection sees the connection refused, which Kubernetes treats as a failed probe anyway. The `503`
`OUT_OF_SERVICE` body is observable only while readiness is refusing traffic and the server is still accepting
connections (an availability change, or the short window at start-up). AC-013 and SC-007's "for the whole of its
graceful shutdown" overstates what a caller can observe (analysis finding U1); the spec wording is for the user to
settle.

**Test approach**: the integration suite publishes `AvailabilityChangeEvent`s (`ReadinessState.REFUSING_TRAFFIC`,
`LivenessState.BROKEN`) and checks status codes and bodies, then restores the states, rather than timing a real
shutdown.

## R-13 Logging (FR-015)

**Findings**: the prototype wrote no log line for successful requests to any of the new endpoints; only rejections
(4xx) were logged, by the existing handlers, at `WARN`. No change needed.

## R-14 Probes and chart

**Decision**: no chart change. The probes stay on `/api/v1/healthcheck` (user decision). The chart's
`prometheus.path` default is already `/prometheus`, so DF-14 needs only `prometheus.enabled: true` later.

*Superseded 2026-12-16 by amendment 3 (D-9)*: `/api/v1/healthcheck` was removed, so the chart (0.0.6) drops its three
probe-path overrides and uses the `java` chart's defaults: readiness `/health/readiness`, liveness and start-up
`/health/liveness`. Probe timings were never overridden and are unchanged.

## R-15 Existing tests and documents that change

| Where | Today | Change |
|---|---|---|
| `HealthcheckControllerTest.platformHealthCheckGivesTheSameBodyWithoutTokenOrCorrelationId` (unit, `@WebMvcTest`) | `/health` → `ok` | Move to the integration suite: the framework endpoint isn't in a `@WebMvcTest` slice. Expect `UP` |
| `ReferenceDataOpenApiContractTest.openApiDocumentsThePlatformHealthCheckWithTheSameResponse` | summary "Platform health check", same schema as healthcheck | New operational OpenAPI contract test (R-10) |
| `ReferenceDataFunctionalTest.platformHealthCheckNeedsNoTokenAndAnswersLikeTheHealthcheck` | `{"status":"ok"}` | `{"status":"UP"}` |
| `DeploymentSmokeTest.platformHealthCheckIsUp` | `ok` | `UP`; plus new checks (FR-018) |
| `BearerTokenAuthenticationFilterTest`, `CorrelationIdFilterTest` | `/health` exempt | Unchanged, plus the four new paths |
| Postman `GET /health - platform health check` | `ok` | `UP`; plus new requests (FR-017) |
| README, `CLAUDE.md`, 014 `spec.md` FR-024 | `/health` returns `ok` | `UP`, noting 016 superseded the body |
