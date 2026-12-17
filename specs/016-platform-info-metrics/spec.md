# Feature Specification: Platform health, info and Prometheus metrics endpoints

**Feature Branch**: `016-platform-info-metrics`

**Created**: 2026-12-15

**Status**: Draft

**Input**: User description: "016 — Platform info and Prometheus metrics endpoints. Add two operational endpoints to ctam-jomockapi so HMCTS platform tooling can see what is deployed and monitor it: (1) an info endpoint returning build details (application name, version, git commit, build time) and (2) a Prometheus-format metrics endpoint exposing JVM, process and HTTP server request metrics via Micrometer. Use Spring Boot Actuator only for these two endpoints, at /actuator/info and /actuator/prometheus; every other Actuator endpoint (env, beans, heapdump, threaddump, loggers, shutdown, health, etc.) must stay disabled and unexposed, and Actuator's own health endpoint must not be enabled, so the existing hand-rolled /health (required by the HMCTS Jenkins library's post-deploy check) and /api/v1/healthcheck (used by the Kubernetes probes) stay exactly as they are (constitution Principle II). Both new endpoints are unauthenticated and exempt from correlation IDs as metrics/info-style endpoints (Principle XIV), and that relaxation must be an explicit, agreed decision in the spec (Principle XV); they must expose no secrets, configuration values or tokens. The E-Links API contract and every existing response must be unchanged (Principle I). Both endpoints must appear in the OpenAPI document and the Postman collection (Principles XVII, XVIII), with tests at unit/integration/functional level, and the smoke tests should check them on a deployed copy. Liveness/readiness endpoints and Application Insights are out of scope."

**Amendments** (2026-12-15):

1. "Please include health api also as part of this": health, liveness and readiness endpoints added, with the Kubernetes probes left on `/api/v1/healthcheck`.
2. "HMCTS root layout": every operational endpoint is served at the root, as the HMCTS Spring Boot template and `java` chart expect (`/health`, `/health/liveness`, `/health/readiness`, `/info`, `/prometheus`), not under `/actuator`. `/health` is therefore served by the framework and answers `{"status":"UP"}`, replacing 014's hand-rolled `{"status":"ok"}` at that path.

**Amendment** (2026-12-16):

3. "Please remove the /api/v1/healthcheck completely since we have actuators health checks": the E-Links healthcheck route is removed, and the Kubernetes probes move to the chart's defaults (`/health/readiness`; `/health/liveness` for liveness and start-up). This is contract deviation D-9 (Contract Deviations).

These amendments supersede the parts of the original description that conflict with them (the `/actuator` paths, health being out of scope, `/health` staying hand-rolled, and `/api/v1/healthcheck` and the probes staying as they are). Clarifications records each decision.

## Clarifications

### Session 2026-12-15

- Q: Which operational endpoints does this feature add? → A: Info, Prometheus metrics, and health with liveness and readiness. Application Insights is out of scope (user decisions, 2026-12-15).
- Q: How are they provided? → A: By the framework's management endpoints (Spring Boot Actuator, with Micrometer for metrics), limited to the endpoints this spec names. This reverses 014's decision not to add Actuator, which was made when the service had no need for metrics or the HMCTS health layout.
- Q: Which paths? → A: The HMCTS root layout, as in `hmcts/spring-boot-template` (management base path `/`, exposing `health`, `info` and `prometheus`) and the `hmcts/chart-java` defaults (probes on `/health/liveness` and `/health/readiness`, Prometheus path `/prometheus`): `/health`, `/health/liveness`, `/health/readiness`, `/info` and `/prometheus` (user decision, 2026-12-15).
- Q: What happens to the existing `/health`? → A: The framework's health endpoint takes over the path. It answers `200` with `{"status":"UP"}` instead of `{"status":"ok"}`. This supersedes the response body in 014 FR-024; the path, the absence of a token and the correlation-ID exemption are unchanged. The Jenkins library's post-deploy check accepts any status of 300 or below, so it is unaffected (014 research R-15). `/api/v1/healthcheck` stays hand-rolled and unchanged.
- Q: Do the Kubernetes probes move? → A: No. Readiness, liveness and startup probes stay on `/api/v1/healthcheck`, so the chart is unchanged (user decision, 2026-12-15). Moving them to the chart's defaults is a possible later change. *Superseded by the 2026-12-16 session: the probes moved to the chart's defaults (amendment 3, D-9).*
- Q: How much does health reveal? → A: Only a `status` value, never component names or details, whoever calls. This differs from the HMCTS template (`show-details: always`) because these endpoints have no token here.
- Q: Are the new endpoints authenticated, and do they get correlation IDs? → A: Neither. They are unauthenticated and exempt from correlation IDs, as health/info/metrics-style endpoints (Principle XIV), and this relaxation is recorded here as an explicit decision (Principle XV). FR-009, FR-010 and FR-022 bound what they may reveal.
- Q: Does this fit constitution Principle II? → A: Principle II requires health responses to be a small JSON body with a `status` field, which `{"status":"UP"}` is, and says health must not be *assumed* to be served by the framework merely because the dependency is present. Here the framework serves `/health` because this spec configures it to, and `/api/v1/healthcheck` stays a hand-rolled controller. `/speckit-analyze` should confirm this reading. *Superseded in part by the 2026-12-16 session: `/api/v1/healthcheck` was removed (D-9), so no health check is hand-rolled.*
- Q: What should the `/info` response contain, exactly? → A: The standard Spring Boot shape: `build` (`name`, `version`, `time`, `artifact`, `group`) and `git` (`branch`, `commit.id` shortened to 7 characters, `commit.time`).
- Q: What version number should `/info` report as `build.version`? → A: A fixed `0.0.1`, set in the build as in the HMCTS template, raised by hand only for a meaningful release; the git commit identifies each build.
- Q: Which content type should `/health`, `/health/liveness`, `/health/readiness` and `/info` send back? → A: `application/json` by default (so `/health`'s content type is unchanged); the framework's vendor type only when a caller's `Accept` header asks for it.

### Session 2026-12-16

- Q: Does `/api/v1/healthcheck` stay? → A: No. It is removed completely, because the Actuator health endpoints now cover it (user decision, 2026-12-16; amendment 3). The path is in the E-Links contract (001), so its removal is contract deviation D-9, documented and agreed here under the constitution's Compliance review rule; no constitution amendment is needed. This supersedes the 2026-12-15 answers that kept it hand-rolled and kept the probes on it.
- Q: What does the removed path answer? → A: Whatever any other unknown `/api/` path answers: `401` without a valid token (nothing under `/api/` is exempt from the token any more), the shared `404` with one, and a correlation ID either way. It is no longer in the OpenAPI document or the Postman collection.
- Q: Where do the probes go? → A: To the HMCTS `java` chart's defaults, by removing the chart's three probe-path overrides: readiness on `/health/readiness`, liveness and start-up on `/health/liveness`. The chart version is raised. A fault in the framework's availability states can now take pods out of service, which is what those states are for (readiness reports `OUT_OF_SERVICE` during graceful shutdown, R-12).
- Q: Does this still fit Principle II? → A: Principle II's health-shape rule holds: every health response is a small JSON body with a `status` field. Its note that a hand-rolled controller is the established convention no longer describes this service, since no health check is hand-rolled; the framework serves them because this spec configures it to, which is the reading already recorded in the plan's Complexity Tracking. `/speckit-analyze` and the PR reviewer should confirm it.

## User Scenarios & Testing *(mandatory)*

*Acceptance scenario and edge case IDs below (`AC-`/`EC-`) are stable identifiers referenced from plan.md, tasks.md and the other design documents.*

### User Story 1 - Operator sees exactly what is deployed (Priority: P1)

As an operator or tester of a deployed copy (preview, AAT staging or the long-lived AAT copy), I want to ask the service which build it is running, so that I can tell whether a fix has reached that environment without reading pipeline logs or cluster state.

**Why this priority**: Since 015, `master` builds reach AAT through Flux image updates, and a reported problem is only actionable once you know which commit the copy runs. This is the cheapest, most-used of the new endpoints and is useful on its own.

**Independent Test**: Start the service from a build made in a git checkout, call the info endpoint with no credentials, and confirm it names the application, its version, the commit and the build time, and nothing else.

**Acceptance Scenarios**:

1. **AC-001**: **Given** a running copy built from a git checkout, **When** a caller sends `GET /info` with no credentials, **Then** the response is `200` with a JSON body in the standard shape of FR-001: `build` giving the name `ctam-jomockapi`, version, time, artifact and group, and `git` giving the branch, the shortened commit id and the commit time it was built from.
2. **AC-002**: **Given** the same copy, **When** the commit in the response is compared with the commit the copy's image was built from, **Then** they are the same.
3. **AC-003**: **Given** a running copy, **When** the info response is inspected, **Then** it contains no environment variables, configuration values, host names, tokens or other secrets (FR-009).

---

### User Story 2 - Platform tooling scrapes service metrics (Priority: P2)

As platform monitoring tooling, or an engineer investigating behaviour, I want a metrics endpoint in the standard Prometheus text format at the HMCTS chart's default path, so that request rates, response statuses, latencies, memory and thread use can be collected and graphed in the same way as other HMCTS services.

**Why this priority**: It gives monitoring parity with other HMCTS services, but nothing yet scrapes it (see Assumptions), so it is less immediately useful than knowing what is deployed.

**Independent Test**: Make some requests to the API (successful and failing), then call the metrics endpoint with no credentials and confirm the response is valid Prometheus text containing JVM, process and HTTP request metrics that reflect those requests.

**Acceptance Scenarios**:

1. **AC-004**: **Given** a running copy, **When** a caller sends `GET /prometheus` with no credentials, **Then** the response is `200` in the Prometheus text exposition format.
2. **AC-005**: **Given** a running copy, **When** the metrics response is read, **Then** it includes JVM metrics (memory, garbage collection, threads), process metrics (CPU, uptime) and HTTP server request metrics (count and duration).
3. **AC-006**: **Given** that callers have made requests to reference-data and People routes, including some that returned `400`, `401` and `404`, **When** the metrics are read, **Then** the HTTP request metrics count those requests by method, route template and status.
4. **AC-007**: **Given** requests whose paths contain caller-supplied values (a person id, a reference id, an unknown attribute name, a path that matches no route), **When** the metrics are read, **Then** no caller-supplied value appears in any metric name or label: routes are identified by their template, and unmatched paths share one fixed label (FR-010).

---

### User Story 3 - Nothing else changes (Priority: P1)

As a consumer of the mock, or the Jenkins pipeline and Kubernetes probes that already depend on it, I want every existing route to behave as before (apart from `/health`'s agreed new body), and no other management capability to become reachable, so that adding operational endpoints neither breaks integrations nor opens new ways in.

**Why this priority**: It ranks with User Story 1 because a regression here breaks deployments (`/health` is called by the pipeline; the probes used `/api/v1/healthcheck` until amendment 3 moved them to `/health/liveness` and `/health/readiness`) or exposes internals; it constrains how the other stories are built.

**Independent Test**: Run the existing suites, Postman collection and smoke tests (with only `/health`'s expected body updated), and probe a list of other well-known management paths, confirming each gives the service's ordinary `404`.

**Acceptance Scenarios**:

1. **AC-008** (amended 2026-12-16, D-9): **Given** the feature is in place, **When** `/api/v1/healthcheck` is called without a token, **Then** it returns `401` like any other `/api/` path, and with a valid token the shared `404`, each with a correlation ID; and **When** `/health` is called, **Then** it returns `200` with exactly `{"status":"UP"}`, unauthenticated and without a correlation ID.
2. **AC-009**: **Given** the feature is in place, **When** any existing E-Links route is called, **Then** its status codes, headers and bodies are unchanged, including authentication and correlation-ID behaviour.
3. **AC-010**: **Given** the feature is in place, **When** a caller requests any other management path, including `/actuator`, `/actuator/health`, `/actuator/info`, `/env`, `/beans`, `/configprops`, `/heapdump`, `/threaddump`, `/loggers`, `/mappings`, `/metrics`, `/shutdown`, `/info/anything` and `/prometheus/anything`, **Then** the response is the service's ordinary `404` error response, the same as for any unknown path.
4. **AC-011**: **Given** the feature is in place, **When** a caller uses a method other than `GET` on any new endpoint, **Then** it is rejected and nothing changes.
5. **AC-016**: **Given** a pull-request or `master` build, **When** the Jenkins library's post-deploy check polls `/health` on the new copy, **Then** it passes as before.

---

### User Story 4 - Monitoring checks health the standard HMCTS way (Priority: P2)

As platform monitoring, or an engineer used to other HMCTS Spring Boot services, I want the standard HMCTS health, liveness and readiness endpoints, so that the service can be checked with the same paths and response shape as its neighbours, and so that a copy that is starting or shutting down reports that it isn't ready.

**Why this priority**: `/health` and `/api/v1/healthcheck` already tell the pipeline and the probes the service is up, so this adds consistency and a readiness signal rather than a missing capability.

**Independent Test**: Start the service, call the three health endpoints with no credentials and confirm each answers `200` with only a `status` of `UP`; then begin a graceful shutdown and confirm readiness reports that the copy is out of service.

**Acceptance Scenarios**:

1. **AC-012**: **Given** a running copy that is accepting traffic, **When** a caller sends `GET /health`, `GET /health/liveness` or `GET /health/readiness` with no credentials, **Then** each response is `200`, with content type `application/json` (FR-027) and the JSON body `{"status":"UP"}` and nothing else.
2. **AC-013**: **Given** a copy that has started shutting down, or has not finished starting, **When** a caller sends `GET /health/readiness`, **Then** the response is `503` with the JSON body `{"status":"OUT_OF_SERVICE"}`.
3. **AC-014**: **Given** a running copy, **When** any health response is inspected, **Then** it contains no component names, details, disk figures, versions or other internal information: only `status`.
4. **AC-015**: **Given** a running copy, **When** a caller requests a health path that isn't one of the three, such as `/health/diskSpace`, `/health/ping` or `/health/anything`, **Then** the response is the service's ordinary `404`.

---

### Edge Cases

- **EC-001**: The build runs outside a git checkout (for example from a source archive). The info endpoint still responds `200` with the `build` object; the `git` object is omitted rather than invented, and the build does not fail.
- **EC-002**: A caller sends a token on a request to any new endpoint, valid or not. The response is the same as without one: these endpoints never return `401`.
- **EC-003**: A caller sends an `X-Correlation-Id` header to any new endpoint. It is not echoed, as for the existing health checks.
- **EC-004**: A caller probes paths that would normally expose internals (`/env`, `/heapdump`, `/actuator/env` and others in AC-010). Each returns the ordinary `404`, never a management response or a redirect.
- **EC-005**: Many distinct invalid paths are requested (for example a scan). The number of distinct HTTP metric series stays bounded, because unmatched paths share one label (FR-010).
- **EC-006**: The metrics endpoint is scraped frequently (for example every 15 seconds). Scraping adds no log line per request and does not slow the API routes noticeably (SC-004).
- **EC-007**: The service runs with no configured connection to any external monitoring system. The new endpoints still work: they only report, they do not push anywhere.
- **EC-008**: The host's disk is nearly full, or some other condition the framework can check by default arises. The health endpoints still report only on the service's own availability (FR-021): no disk, database or downstream check can turn them `DOWN`, so a full disk can't fail the Jenkins `/health` check.
- **EC-009**: The health endpoints are polled frequently. Like the existing health checks, they write no log line per request and need no token (FR-007, FR-015).
- **EC-010**: The Jenkins post-deploy check polls `/health` while the copy is still starting. Until the copy is ready, `/health` may answer `503`; the check keeps retrying, as it does today while the copy is unreachable, and passes once the copy is up (AC-016).
- **EC-011**: A caller requests `/`. The response is unchanged by this feature: the framework's management index is not served at the root (FR-011).

## Requirements *(mandatory)*

### Functional Requirements

**Info endpoint**

- **FR-001**: The service MUST serve `GET /info`, returning `200` with a JSON body in the standard Spring Boot shape: a `build` object with `name` (`ctam-jomockapi`), `version` (`0.0.1`, FR-026), `time`, `artifact` and `group`, and a `git` object with `branch`, `commit.id` (the commit the build was made from, shortened to 7 characters) and `commit.time`. No other top-level object or field MAY appear.
- **FR-002**: The build details MUST be recorded when the service is built, not read at run time from the environment, so that the deployed image reports the build it contains (AC-002).
- **FR-026**: The build MUST set the service's version to `0.0.1`, as the HMCTS Spring Boot template does, so `build.version` is never `unspecified`. It changes only when someone raises it deliberately; the git commit, not the version, identifies a build.
- **FR-003**: If the git details can't be determined at build time, the info response MUST omit the `git` object, and the build MUST still succeed (EC-001).

**Metrics endpoint**

- **FR-004**: The service MUST serve `GET /prometheus`, returning `200` in the Prometheus text exposition format. The path MUST match the HMCTS `java` chart's default Prometheus path.
- **FR-005**: The metrics MUST include JVM memory, garbage collection and thread metrics, process CPU and uptime metrics, and HTTP server request metrics (count and duration by method, route template and status).
- **FR-006**: Every metric MUST carry an `application` label with the value `ctam-jomockapi`, so that a shared monitoring system can tell this service's series apart.

**Health endpoints**

- **FR-020**: The service MUST serve `GET /health`, `GET /health/liveness` and `GET /health/readiness`. While the service is running and accepting traffic, each MUST return `200` with exactly `{"status":"UP"}`. `/health` replaces the hand-rolled controller mapping at that path (Clarifications), superseding 014 FR-024's `{"status":"ok"}` body.
- **FR-021**: Health MUST reflect only the service's own availability: liveness whether the application is running correctly, readiness whether it is accepting traffic, and `/health` both together. No disk-space, database or downstream check MAY contribute (EC-008), in keeping with 001's rule against downstream dependency checks.
- **FR-022**: Health responses MUST contain only the `status` field: never component names, details or groups, whoever calls (AC-014).
- **FR-023**: While the service is starting or shutting down and is not accepting traffic, readiness MUST return `503` with `{"status":"OUT_OF_SERVICE"}` (AC-013); while the application is broken (liveness lost), liveness and `/health` MUST return `503` with `{"status":"DOWN"}`.
- **FR-027**: `/health`, `/health/liveness`, `/health/readiness` and `/info` MUST answer with content type `application/json` when the caller sends no `Accept` header, `*/*` or `application/json`, so `/health`'s content type is unchanged. They MAY answer with the framework's own vendor JSON type only when the caller's `Accept` header asks for that type.
- **FR-024**: Only the three health paths in FR-020 MAY respond; every other path under `/health/` MUST return the ordinary `404` (AC-015).

**Access and exposure**

- **FR-007**: Every new or replaced endpoint (FR-001, FR-004, FR-020) MUST be reachable without a bearer token and MUST NOT return `401`, whatever `Authorization` header is sent (Principle XV relaxation, recorded in Clarifications).
- **FR-008**: Every new or replaced endpoint MUST be exempt from correlation IDs in the same way as the existing health checks: no `X-Correlation-Id` header is generated or echoed (Principle XIV). The exemption MUST be limited to exactly `/health`, `/health/liveness`, `/health/readiness`, `/info` and `/prometheus` (`/api/v1/healthcheck` was removed by amendment 3, D-9).
- **FR-009**: No new endpoint MAY reveal environment variables, configuration properties, bearer tokens, Key Vault values, host or pod names, file paths, or any other secret or internal setting. The info response MUST contain only the fields in FR-001.
- **FR-010**: No metric name or label MAY contain a caller-supplied value. HTTP request metrics MUST identify a request by its route template (for example `/api/v1/people/{id}`), and every request that matches no route MUST share one fixed label.
- **FR-011**: No other management endpoint MAY be reachable over HTTP, at the root or under `/actuator`. In particular no management index is served, and every path listed in AC-010 MUST return the service's ordinary `404` error response.
- **FR-012**: Every new endpoint MUST accept only `GET`; any other method MUST be rejected with the service's ordinary error response for an unsupported method.

**No change elsewhere**

- **FR-013** (amended 2026-12-16, D-9): `/api/v1/healthcheck` MUST NOT be served. Like any other unknown `/api/` path it MUST return `401` without a valid token and the shared `404` with one, with a correlation ID, and MUST NOT appear in the OpenAPI document or the Postman collection. The Kubernetes probes MUST use the `java` chart's default paths (readiness `/health/readiness`, liveness and start-up `/health/liveness`), with no probe-path override in any values file, and the chart version MUST be raised. `/health` keeps its path, its open access and its correlation-ID exemption; only its body changes (FR-020). *Before amendment 3 this required `/api/v1/healthcheck` and the probes to stay unchanged.*
- **FR-014**: Every existing E-Links route MUST keep its current behaviour exactly: paths, status codes, headers, bodies, authentication and correlation IDs (Principle I).
- **FR-015**: Requests to the new endpoints MUST NOT write a log line per request beyond what the existing health checks write.
- **FR-025**: The Jenkins library's post-deploy `/health` check MUST keep passing on preview and AAT staging copies (AC-016, EC-010).

**Documentation and tests**

- **FR-016**: Every new or replaced endpoint MUST appear in the generated OpenAPI document and Swagger UI, documented as unauthenticated operational endpoints with their response types, including readiness's `503` (Principle XVIII). `/health`'s documented response MUST change to `{"status":"UP"}`.
- **FR-017**: The Postman collection MUST gain a request with test scripts for each new endpoint, checking status, content type and the required fields, `status` value or metric families, using environment variables only (Principle XVII); the existing `/health` request's expected body MUST change to `{"status":"UP"}`.
- **FR-018**: The deployed-copy smoke tests MUST check that every new endpoint answers `200` without a token (each health endpoint with exactly `{"status":"UP"}`), and that management paths such as `/env` and `/actuator` return `404` (AC-010).
- **FR-019**: Automated tests MUST cover every acceptance scenario and edge case above at the unit, integration and functional levels the constitution requires, and `./gradlew check` MUST pass, including the dependency vulnerability scan with any new libraries. Existing tests that pin `/health`'s `{"status":"ok"}` body MUST be updated to `{"status":"UP"}`, and nothing else in them may change.

### Key Entities

- **Build information**: what the info endpoint reports. `build`: name, version, time, artifact, group; `git` (when known): branch, shortened commit id, commit time. Fixed when the service is built.
- **Health status**: what a health endpoint reports. One value: `UP`, `DOWN` or `OUT_OF_SERVICE`, decided by the service's own availability only.
- **Metric series**: a named measurement with labels (for example HTTP request count by method, route template and status). Its labels come only from a fixed set of values the service defines, never from caller input.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: For any deployed copy, an operator can find out which commit it runs with one unauthenticated request, in under 5 seconds, without access to Jenkins or the cluster.
- **SC-002**: A standard Prometheus scraper pointed at a deployed copy with the HMCTS chart's default path collects JVM, process and HTTP request metrics with no parse errors.
- **SC-003**: 100% of the existing automated tests, Postman checks and deployed-copy smoke tests pass, with only `/health`'s expected body changed and tests added for this feature.
- **SC-004**: Each new endpoint answers within the service's existing smoke-test latency targets, and the latency of existing API routes does not measurably change with the metrics in place.
- **SC-005**: 0 of the management paths in AC-010 return anything other than the ordinary `404`.
- **SC-006**: After 10,000 requests to distinct random unknown paths, the number of HTTP request metric series has grown by at most a handful (one per status and method combination), not by thousands.
- **SC-007**: A copy that is shutting down reports itself as not ready (readiness `503`) for the whole of its graceful shutdown, so the readiness probe (now on `/health/readiness`, D-9) takes it out of service.
- **SC-008**: 100% of health responses contain only a `status` field.
- **SC-009**: The first preview build and the first `master` build after this feature merges pass the Jenkins post-deploy `/health` check at the first successful attempt, as builds do today.

## Contract Deviations

Per the constitution's Governance section (Compliance review), intentional deviations from the E-Links contract are recorded here:

| # | Deviation | Reason | Type |
|---|-----------|--------|------|
| D-9 | `GET /api/v1/healthcheck`, documented by the E-Links Swagger ("200 … Service is healthy") and served since 001, is removed. It answers like any unknown `/api/` path (`401` without a token, `404` with one) and is not in the OpenAPI document or Postman | The Actuator endpoints `/health`, `/health/liveness` and `/health/readiness` now report the service's health in the HMCTS layout, so a second, hand-rolled check is redundant; it was used only by this service's own probes, which move to the chart's defaults (user decision, 2026-12-16; amendment 3). A client that called the E-Links healthcheck against the mock must call `/health` instead | Permanent, scope-justified |

## Assumptions

- **Scraping is out of scope**: no Prometheus server or HMCTS monitoring stack is configured to scrape the copy in this feature, and the chart is unchanged (its `prometheus.enabled` stays `false`). Because `/prometheus` is the chart's default path, turning scraping on later needs only that chart value. Wiring a scraper is a deferred item (DF-14).
- **Reachability**: on deployed copies the endpoints are reachable wherever the service is, through the same ingress; access is limited by the network (HMCTS internal network and VPN), not by a token.
- **Contract**: the new endpoints are operational endpoints outside the E-Links contract, like `/health` (014). No E-Links path is at the root, so the root layout can't collide with the contract. They add no contract deviation (Principle I). Removing the E-Links `/api/v1/healthcheck` does: D-9.
- **Probes and pipeline**: since amendment 3 the chart's probes use the chart's defaults, `/health/readiness` and `/health/liveness`, so the framework's availability states decide when pods receive traffic and when they restart. `/health`, which Jenkins checks, is served by the framework, which is why FR-021 keeps it and the probe endpoints free of disk and downstream checks and SC-009 checks the first builds.
- **Other documents**: 014's spec, the README, `CLAUDE.md`, the Postman collection and the OpenAPI description that state `/health` returns `{"status":"ok"}` are updated in this feature to `{"status":"UP"}`, with a note that 016 superseded 014 FR-024's body.
- **Application Insights**: the agent already in the image stays without a connection string; enabling it is out of scope.
- **Dependencies**: adding Actuator and the Prometheus registry adds libraries; they must pass the OWASP scan and dependency locking (`gradle.lockfile`) like any other.
