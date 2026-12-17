# Implementation Plan: Platform health, info and Prometheus metrics endpoints

**Branch**: `016-platform-info-metrics` | **Date**: 2026-12-15 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/016-platform-info-metrics/spec.md`

## Summary

Serve the HMCTS operational endpoints at the root, as the HMCTS Spring Boot template and `java` chart expect: `/health`, `/health/liveness`, `/health/readiness` (each `{"status":"UP"}`), `/info` (build and git details) and `/prometheus` (Prometheus metrics). They come from Spring Boot Actuator with Micrometer's Prometheus registry, limited by configuration to these three endpoint ids. Every other management endpoint returns the service's ordinary `404`. `/health` moves from the hand-rolled controller to the framework, and its body changes from `ok` to `UP`. Every E-Links route is unchanged except `/api/v1/healthcheck`, which amendment 3 (2026-12-16) removed as contract deviation D-9, moving the probes to the chart's defaults (`/health/readiness`, `/health/liveness`).

A prototype (research.md) showed that configuration alone gets most of the way. Four small pieces of code close the gaps it found:

1. **`EndpointMediaTypes` bean**: `application/json` by default instead of the vendor type (FR-027, R-6).
2. **`HealthStatusOnlyAdvice`**: reduces every health body to `status`, because Spring Boot lists group names on `/health` and has no setting to hide them (FR-022, R-4).
3. **`UnknownHealthPathFilter`**: turns the framework's empty-bodied `404` under `/health/` into the shared error shape (Principle IX, R-5).
4. **`CorrelationIdFilter`**: four more exempt paths (FR-008, R-9).

The OpenAPI customiser documents the new endpoints, including liveness and readiness, which springdoc doesn't generate (R-10). `build.gradle` sets the version, build info and git info (R-7).

## Technical Context

**Language/Version**: Java 25; Gradle DSL (Groovy); YAML

**Primary Dependencies**: Spring Boot 4.1.1 (unchanged). New: `spring-boot-starter-actuator` (managed), `micrometer-registry-prometheus` (managed, runtime only), Gradle plugin `com.gorylenko.gradle-git-properties` 2.5.4 (R-1, R-7)

**Storage**: N/A. Build and git details are files written into the jar at build time.

**Testing**: The existing JUnit 5 suites. Unit tests for the filter, advice and media-type bean; integration tests for the endpoints (they need the full context, since a `@WebMvcTest` slice has no Actuator); functional tests over HTTP; smoke checks on deployed copies; an OpenAPI contract test.

**Target Platform**: Unchanged: local, AKS preview, AAT (HMCTS `java` chart, port 8080)

**Project Type**: Web service (existing)

**Performance Goals**: The existing smoke latency guards apply to the new endpoints (SC-004). Micrometer's per-request timer adds microseconds; no measurable change to API routes is expected, and the existing latency guards check it.

**Constraints**:
- No change to E-Links routes or Jenkins (FR-014). Since amendment 3, `/api/v1/healthcheck` is removed and the chart's probes use its defaults (FR-013, D-9).
- No management endpoint beyond the three ids (FR-011).
- The OWASP scan must pass with the new libraries (R-1).
- `-Werror`, Checkstyle and the coverage gate (90% lines, 80% branches) as today.

**Scale/Scope**: About 4 new main classes and 2 documentation records, 6 edited main files, about 8 test classes new or edited, the Postman collection, OpenAPI, README, `CLAUDE.md` and a note in 014's spec.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design (below).*

| Principle | Check | Result |
|---|---|---|
| I. Contract-first | No E-Links path, method, status or body changes (FR-014), except the removal of `/api/v1/healthcheck`, documented and agreed as deviation D-9 (amendment 3, 2026-12-16) under the Compliance review rule. The new paths are operational, outside the contract, like `/health` (014), and can't collide with it (no E-Links path is at the root) | Pass (D-9 documented and agreed) |
| II. Spring Boot architecture; health shape | Layers kept: configuration in `config/`, the filter and advice in `filters/`, documentation records in `domain/`. Every health response is a small JSON body with a `status` field (`{"status":"UP"}`). The framework serves `/health` because the spec configures it to, not because the dependency is present. Since amendment 3 no health check is hand-rolled, which constitution v1.14.0 (2026-12-16) now states directly | Pass |
| III. Reuse | The advice reuses `domain/HealthResponse`; errors reuse `JsonErrorController` and `ErrorResponseFactory`; exemptions reuse `ApiPaths` and `RequestPaths` | Pass |
| IV, V, VI, VII | No data. Health, info and metrics are deterministic for a given build and state. `/prometheus`'s optional `includedNames` and `format` parameters have real effects (R-8). No reference-data change | Pass |
| VIII. Typed models | No `Map` in our code: the advice returns `HealthResponse`, and the OpenAPI schemas use typed documentation records. The framework's own response objects are not our DTOs | Pass |
| IX. Errors | `404`, `405` and `406` use the shared shape (R-11); the empty-bodied `404` under `/health/` is fixed (R-5). Readiness and liveness `503` bodies are health reports, not errors | Pass (reviewed reading, see Complexity Tracking) |
| X. Configuration | Exposure, access, probes and tags are in `application.yml`. The exemption list stays a code constant on purpose, as today, so it can't be widened by configuration | Pass |
| XI. Testability | Unit, integration, functional, smoke and contract coverage per FR-019 | Pass |
| XII. Simplicity | Framework configuration first; four small classes only where the prototype proved configuration insufficient | Pass |
| XIII. Quality gates | New libraries locked and OWASP-scanned; `-Werror`, Checkstyle, JaCoCo, Sonar unchanged | Pass, OWASP scan to be confirmed in implementation |
| XIV. Observability | Correlation-ID exemption extended only to health, info and metrics paths, as Principle XIV allows, and kept a code constant. No new log lines (R-13) | Pass |
| XV. Security by design | Unauthenticated access recorded and agreed in the spec's Clarifications. Exposure limited to three ids with `access.default: none`; status-only health; info limited to build and git; metric labels bounded (FR-009 to FR-011) | Pass |
| XVI. OO design | Small single-purpose classes; no inheritance beyond `OncePerRequestFilter`, as the existing filters | Pass |
| XVII. Postman | New requests with tests for each endpoint, error cases, and `/health`'s new body | Pass |
| XVIII. OpenAPI | Every new or replaced endpoint generated by springdoc and completed by the customiser, with schemas, examples and the `503`; a contract test pins it | Pass |

No amendment is proposed.

## Project Structure

### Documentation (this feature)

```text
specs/016-platform-info-metrics/
├── spec.md
├── plan.md              # this file
├── research.md          # Phase 0
├── data-model.md        # Phase 1
├── quickstart.md        # Phase 1
├── contracts/
│   └── operational-endpoints.md
├── checklists/
│   └── requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
build.gradle                                   # version 0.0.1; buildInfo(); git-properties plugin; actuator + prometheus deps
gradle.lockfile                                # regenerated (--write-locks)
src/main/resources/application.yml             # management.* (R-2, R-4, R-7, R-8); springdoc.show-actuator
src/main/java/uk/gov/hmcts/ctam/jo/
├── config/
│   ├── ApiPaths.java                          # + HEALTH_LIVENESS, HEALTH_READINESS, INFO, PROMETHEUS
│   ├── ManagementEndpointConfig.java          # NEW: EndpointMediaTypes bean, JSON first (R-6)
│   └── OperationalOpenApiConfig.java          # NEW: operational-endpoint customiser (R-10)
├── controllers/
│   └── HealthcheckController.java             # platformHealth() removed (R-3)
├── domain/
│   ├── HealthResponse.java                    # reused by the advice
│   └── BuildInfoResponse.java                 # NEW: documentation-only schema for /info (R-10)
└── filters/
    ├── CorrelationIdFilter.java               # exemption set + 4 paths (R-9)
    ├── HealthStatusOnlyAdvice.java            # NEW: ResponseBodyAdvice, HealthDescriptor -> HealthResponse (R-4)
    └── UnknownHealthPathFilter.java           # NEW: sendError(404) for other /health/* paths (R-5)

src/test/java/uk/gov/hmcts/ctam/jo/
├── config/ManagementEndpointConfigTest.java   # NEW: produced-type order
├── controllers/HealthcheckControllerTest.java # /health test removed (moved to integration)
└── filters/
    ├── CorrelationIdFilterTest.java           # + the four new exempt paths; /health/anything not exempt
    ├── HealthStatusOnlyAdviceTest.java        # NEW
    └── UnknownHealthPathFilterTest.java       # NEW
src/integrationTest/java/uk/gov/hmcts/ctam/jo/
├── InfoEndpointIntegrationTest.java           # NEW (US1): AC-001, AC-003, FR-027
├── ManagementExposureIntegrationTest.java     # NEW (US3): AC-008, AC-010, blocked paths
├── OperationalLoggingIntegrationTest.java     # NEW (US3): FR-015
├── PrometheusEndpointIntegrationTest.java     # NEW (US2): AC-004..AC-007, SC-006
├── HealthEndpointsIntegrationTest.java        # NEW (US4): AC-012..AC-015, availability events (R-12)
├── OperationalOpenApiContractTest.java        # NEW: FR-016
└── ReferenceDataOpenApiContractTest.java      # /health operation test removed (moved)
src/functionalTest/java/uk/gov/hmcts/ctam/jo/
├── InfoEndpointFunctionalTest.java            # NEW (US1)
├── ManagementExposureFunctionalTest.java      # NEW (US3)
├── PrometheusEndpointFunctionalTest.java      # NEW (US2)
├── HealthEndpointsFunctionalTest.java         # NEW (US4)
└── ReferenceDataFunctionalTest.java           # /health body ok -> UP
src/smokeTest/java/uk/gov/hmcts/ctam/jo/
├── DeploymentSmokeTest.java                   # /health UP; + /health/liveness, /health/readiness, /info, /prometheus, /env and /actuator 404 (FR-018)
└── HealthcheckSmokeTest.java                  # + latency guards for the new endpoints (SC-004)

postman/ctam-jomockapi.postman_collection.json # Healthcheck folder renamed "Health and platform"; new requests (FR-017)
README.md, CLAUDE.md                           # endpoints, /health body, DF-14
specs/014-jenkins-preview-deployment/spec.md   # note on FR-024: body superseded by 016
```

**Structure Decision**: The existing single-project, package-by-layer layout (Principle II). The framework provides the endpoints. The repository adds only configuration plus the four small pieces of code the prototype showed are needed, each in the layer package matching its role.

## Phase 0: Research

Done: [research.md](research.md). No `NEEDS CLARIFICATION` remains. Key outcomes: the library set (R-1); root layout with `access.default: none` (R-2); `/health` takeover (R-3); status-only bodies via advice (R-4); the unknown-path filter (R-5); the content-type bean (R-6); build and git info (R-7); bounded metric labels (R-8); exemptions (R-9); OpenAPI (R-10); error shapes (R-11); availability states (R-12).

## Phase 1: Design

- [data-model.md](data-model.md): build information, health status and metric series, with their rules and the availability state transitions.
- [contracts/operational-endpoints.md](contracts/operational-endpoints.md): request and response contract for the five endpoints, the blocked paths and the `/health` change.
- [quickstart.md](quickstart.md): how to check the feature locally, on preview and on AAT.

## Constitution Check (post-design)

Re-checked after Phase 1. The design adds no layer, data, authentication path or contract change beyond those assessed above. Still pass, with the two reviewed readings in Complexity Tracking.

## Deferred Items

| ID | Item | Path to completion |
|---|---|---|
| DF-14 | Nothing scrapes `/prometheus` yet, and no latency histograms are published | A later feature sets the chart's `prometheus.enabled: true` (path already `/prometheus`) and agrees histogram buckets with whoever runs the scraper |

## Complexity Tracking

These are not violations. They are readings of the constitution that `/speckit-analyze` and the PR reviewer should confirm.

| Item | Reading | Why not the alternative |
|---|---|---|
| Principle II: health "MUST NOT be assumed to be served by Spring Boot Actuator … a hand-rolled controller … is the established convention" | `/health`, `/health/liveness` and `/health/readiness` are served by Actuator because this spec deliberately configures it to (user decision, HMCTS root layout). Each returns a small JSON body with a `status` field, as Principle II requires. Amendment 3 removed the hand-rolled `/api/v1/healthcheck` (D-9), so the framework serves every health check and the probes | Hand-rolling liveness and readiness would lose the framework's availability states, which make readiness report `OUT_OF_SERVICE` during shutdown (R-4, R-12) |
| Principle IX: every error response uses the shared error shape | A `503` from readiness or liveness is a health report in the shape Principle II prescribes, not an error. Genuine errors on these paths (`404`, `405`, `406`) use the shared shape | Wrapping a health report in `ErrorResponse` would break the HMCTS health contract that probes and tooling read (`status`) |

## Implementation notes

- **T001 baseline (2026-12-15, `adb8316`)**: `./gradlew check -PskipOwasp` passed. Tests: unit 853, integration 51, functional 719, smoke 22, with none failed or skipped. JaCoCo: lines 98.50% (1248/1267), branches 93.51% (461/493).
- **T012 Phase 2 checkpoint**: `./gradlew check -PskipOwasp` passed. Tests: unit 868 (+15), integration 51, functional 719, smoke 22. Coverage: lines 98.46%, branches 92.53%. Two findings changed the design:
  - An empty `exposure.include` falls back to exposing `health`, so per-endpoint `access` is the switch (research R-2, tasks' exposure rule).
  - The operational OpenAPI documentation lives in a new `config/OperationalOpenApiConfig` rather than in `OpenApiConfig`.
- **All four stories (2026-12-15)**: `./gradlew check -PskipOwasp` passed. Tests: unit 895, integration 158, functional 752, smoke 29. Coverage: lines 98.32%, branches 93.79%. Implementation findings:
  - MockMvc doesn't perform the container's `/error` dispatch, so `UnknownHealthPathFilter` writes the shared `404` through `ErrorResponseFactory`, as `BearerTokenAuthenticationFilter` does, rather than calling `sendError`. It logs at WARN like the exception handler.
  - Spring Boot's health descriptors are sealed, so `HealthStatusOnlyAdviceTest` mocks them.
  - Micrometer labels a `404` written before routing `uri="NOT_FOUND"`, a further fixed value (data-model § 3).
  - `ReferenceDataFunctionalTest`'s `/health` test was renamed `platformHealthCheckNeedsNoTokenAndIsUp`, because "AnswersLikeTheHealthcheck" stopped being true. The `/health` tests in `HealthcheckControllerTest` and `ReferenceDataOpenApiContractTest` moved to the integration suite. This goes beyond FR-019's "nothing else may change" (analysis finding I1).
- **Live jar checks**: every endpoint, content type, blocked path, `405` and `404` was checked over HTTP on port 8099 and matches the contract. During a real graceful shutdown, readiness requests are refused at the connection rather than answered `503` (research R-12, analysis U1).
- **T055 quickstart**:
  - Step 1a: the working tree was built without `.git`. The build succeeded, and `/info` had `build` and no `git` (EC-001).
  - Steps 3 and 4: covered by the live jar checks above.
  - Step 5: covered by `PrometheusEndpointIntegrationTest`.
  - Step 6: newman ran the collection against a local copy: 143 requests, 567 assertions, 0 failed.
- **T054 (2026-12-15)**: `./gradlew check`, with the OWASP scan, passed in 2m 55s. The scan found 0 vulnerabilities, so no suppression was added. It ran locally without an NVD key, updating the 3 November database cache. Tests: unit 895, integration 158, functional 752, smoke 29, against T001's baseline of 853, 51, 719 and 22. Coverage: lines 98.32% (baseline 98.50%), branches 93.79% (baseline 93.51%).
- **Code review fix (2026-12-15)**: `/code-review` found that a build from a source archive (no `.git`) failed `check`, because two `/info` tests required git details, contrary to FR-003. The git assertions now run only when the build wrote `git.properties`, and are skipped otherwise. I checked this in a copy without `.git`: the `/info` integration and functional tests pass with one skip each.
- **Second code review (2026-12-15)**: by default the git-properties plugin wrote 19 keys into the jar, including the build user's name and email, the build host, the commit message and `git.remote.origin.url`. `/info` showed none of them, but anyone who could pull the image could read them. `gitProperties.keys` now limits the file to `git.branch`, `git.commit.id`, `git.commit.id.abbrev` and `git.commit.time`. I checked the rebuilt jar, and `check -PskipOwasp` passes.
- **Jenkins PR #28 (2026-12-15)**:
  - Build 1 failed `processResources`, because the pipeline writes its own `src/main/resources/META-INF/build-info.properties` at the path `bootBuildInfo` uses. `processResources` now drops the pipeline's copy, and `.gitignore` lists it.
  - Build 2 failed the Security stage (any CVSS, shared HMCTS database) on CVE-2026-42154 (CVSS 7.5) against `micrometer-registry-prometheus-1.17.1.jar`. The database maps that Java registry to the Prometheus server CPE (`cpe:/a:prometheus:prometheus`). The CVE is in the server's remote-read endpoint, a separate Go program that this service neither runs nor embeds. Upgrading Micrometer wouldn't help, because its 1.x versions are all below the fixed server version (3.5.3).
  - `config/owasp/suppressions.xml` now suppresses that one wrong product match for this jar only, with the reason (Principle XIII). CVEs filed against Micrometer itself are still reported.
  - This overrides T054's "no suppression was added". T054's local scan didn't flag the jar, because the local NVD data doesn't map it to that CPE. A local Jenkins-like rerun (autoUpdate off, any CVSS) loaded the file and found 0 vulnerabilities in 78 dependencies.
- **T056, in part (2026-12-15)**: Jenkins build #4 on PR #28 (commit `103514a`) passed. It ran the security scan (0 vulnerabilities), unit tests, Sonar, the image build, the preview deployment and its post-deploy `/health` check, then the `Smoke Test - AKS preview` and `Functional Test - preview` stages. Build #3 had failed only because the pipeline checked `/health` before the new preview DNS record could be resolved, which is a timing problem in the pipeline library. Still to do: whether the `/health` check passed at its first attempt (SC-009) needs the build #4 log, and `/info`'s `git.branch` on preview hasn't been read (R-7), because the copy was removed after the run and can't be reached from outside the HMCTS network.
- **Postman environments for deployed copies (2026-12-15)**: `postman/` now has AAT and prod environments next to local and preview, with the same variables. They hold the address but leave `bearerToken` empty (Postman type `secret`), so no AAT or prod token is committed. This replaces 015's "no AAT environment is added" and keeps its reason. The prod address follows HMCTS naming and is unverified, because production isn't deployed (DF-13). A collection-level pre-request script fails a request at once when `baseUrl` is unset or still has preview's `<N>` placeholder, or when `bearerToken` is empty and the request sends it. No request or test changed. newman against a local copy: the local environment and the AAT environment with a token both passed (143 requests, 567 assertions); the AAT environment without a token failed the 109 token-bearing requests with the guard's message; preview with `<N>` failed all 143 with the `baseUrl` message.
- **Amendment 3: `/api/v1/healthcheck` removed (2026-12-16)**: at the user's request ("remove the /api/v1/healthcheck completely since we have actuators health checks"), recorded as contract deviation D-9 in the spec, with FR-008, FR-013, AC-008 and SC-007 amended. No constitution amendment: Principle I allows a documented, agreed deviation.
  - Removed `HealthcheckController`, `HealthcheckControllerTest`, `HealthcheckSmokeTest` and `ApiPaths.HEALTHCHECK`. `BearerTokenAuthenticationFilter` now protects everything under `/api/`, with no exemption, and `CorrelationIdFilter`'s exemption is the five operational paths. `HealthResponse` stays: it documents the health bodies and is what `HealthStatusOnlyAdvice` writes.
  - Chart 0.0.6: `values.yaml` drops its three probe-path overrides, so the `java` chart's defaults apply (readiness `/health/readiness`, liveness and start-up `/health/liveness`). `DeploymentValuesTest` checks that no values file overrides them.
  - Tests that used the old path now check that it gets `401` without a token and `404` with one, with a correlation ID (`ManagementExposureIntegrationTest`, `ReferenceDataFunctionalTest`, the filter unit tests) and that OpenAPI no longer lists it (`ReferenceDataOpenApiContractTest`). Tests that used it as a convenient unauthenticated path now use `/health`.
  - Postman: the two healthcheck requests are gone; `POST /health` → `405` with `Allow: GET` replaces the method-not-allowed check.
  - Earlier specs (001, 002 AC-018 and FR-020, 014) are left as historical records; this spec supersedes them for the healthcheck.
- **Constitution v1.14.0 (2026-12-16)**: at the user's request, Principle II was amended (its own commit, MINOR) to say that health checks are served by Spring Boot Actuator, configured explicitly at the HMCTS root layout, status-only, with the probes on the `java` chart's defaults. The Complexity Tracking row for Principle II is therefore no longer a reading to confirm; it is kept as the record of the decision. The amendment is provisional until reviewed in PR #28.
