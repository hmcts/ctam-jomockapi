---

description: "Task list for 016-platform-info-metrics"
---

# Tasks: Platform health, info and Prometheus metrics endpoints

**Input**: Design documents from `/specs/016-platform-info-metrics/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/operational-endpoints.md](./contracts/operational-endpoints.md), [quickstart.md](./quickstart.md)

**Tests**: Required. The spec (FR-019) and the constitution (Principle XI) require unit, integration (including the OpenAPI contract), functional and smoke coverage. New main classes are built test-first: write the unit test and see it fail before writing the class.

**Amendment 3 (2026-12-16)**: the tasks below record the work as done before `/api/v1/healthcheck` was removed (contract deviation D-9). Where they keep that path, its tests or the probes unchanged, the spec's amended FR-008, FR-013, AC-008 and SC-007 and the plan's "Amendment 3" note now apply.

**Organization**: Tasks are grouped by user story (spec.md US1 to US4). Story phases run in priority order: P1 (US1, US3), then P2 (US2, US4). US3 guards everything else, so its checks are written early and extended as each later story exposes another endpoint.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story this task belongs to (US1 to US4)
- Every task names exact file paths

## Path Conventions

Single Gradle project at the repository root. Base package `uk.gov.hmcts.ctam.jo`, abbreviated below as `…/jo/`.
- Main code: `src/main/java/…/jo/` and `src/main/resources/`
- Test suites: `src/test/java/…/jo/` (unit), `src/integrationTest/java/…/jo/`, `src/functionalTest/java/…/jo/`, `src/smokeTest/java/…/jo/`
- Shared test helpers: `src/testFixtures/java/…/jo/testsupport/` (`ContractMessages`, `ErrorResponseAssertions.assertErrorBody`, `JsonTrees`, `TestTarget`, `TestTokens`). Functional HTTP helper: `src/functionalTest/java/…/jo/testsupport/ReferenceDataHttp` (`send(method, path[, authorization])`).
- Integration tests follow `ErrorShapeIntegrationTest`'s set-up (`@SpringBootTest`, `@AutoConfigureMockMvc`, `@ActiveProfiles("test")`). Actuator endpoints aren't in a `@WebMvcTest` slice, so every endpoint test that needs them is an integration or functional test.

Rn means a decision in [research.md](./research.md). The expected bodies, content types and blocked paths are in [contracts/operational-endpoints.md](./contracts/operational-endpoints.md).

**Exposure rule** (amended in T012, research R-2): Phase 2 sets the final `exposure.include` list (`health, info, prometheus`) and leaves every endpoint's `access` at the default `none`, so nothing new is reachable and the controller still serves `/health`. An empty exposure list falls back to the framework's default (`health`), so it can't keep an endpoint off. Each story switches on only its own endpoint with `management.endpoint.<id>.access: read-only`: US1 `info`, US2 `prometheus`, US4 `health`. Never switch on an id before its story's tests exist.

---

## Phase 1: Setup

**Purpose**: Start from a known-green baseline.

- [X] T001 Run `./gradlew check -PskipOwasp` on branch `016-platform-info-metrics` before any change. Record the per-suite test counts and the JaCoCo line and branch coverage (from build/reports/jacoco/test/jacocoTestReport.xml) under a new `## Implementation notes` heading at the end of specs/016-platform-info-metrics/plan.md
- [X] T002 [P] In specs/016-platform-info-metrics/checklists/requirements.md, replace the stale note that lists "the build version" as an open planning item with a note that clarification Q2 fixed it at `0.0.1` (FR-026). Leave every checkbox line unchanged

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Libraries, build details, the closed-by-default management configuration, the shared paths, the correlation-ID exemptions and the content-type bean (R-1, R-2, R-6, R-7, R-9). Every story needs these.

**⚠️ CRITICAL**: No user-story phase can start until this phase is complete and T012 is green.

- [X] T003 In build.gradle:
  - add `implementation 'org.springframework.boot:spring-boot-starter-actuator'` and `runtimeOnly 'io.micrometer:micrometer-registry-prometheus'` (both versions managed by Spring Boot, no version literal);
  - add the plugin `id 'com.gorylenko.gradle-git-properties' version '2.5.4'`;
  - set `version = '0.0.1'` beside `group` (FR-026);
  - add `springBoot { buildInfo() }`;
  - add `gitProperties { failOnNoGitDirectory = false }` (FR-003, EC-001).

  Then run `./gradlew dependencies --write-locks` and commit the regenerated gradle.lockfile. Expect the 17 new entries listed in R-1, plus any test-configuration entries
- [X] T004 Append a `management:` block to src/main/resources/application.yml:
  - `endpoints.access.default: none`
  - `endpoints.web.base-path: /`
  - `endpoints.web.exposure.include: health, info, prometheus` (final; each endpoint's `access` stays `none` until its story, per the exposure rule)
  - `endpoint.health.show-details: never`, `endpoint.health.show-components: never`, `endpoint.health.probes.enabled: true`
  - `health.defaults.enabled: false`
  - `info.git.mode: simple`
  - `metrics.tags.application: ${spring.application.name}`

  Also add `springdoc.show-actuator: true` under the existing `springdoc` settings, or a new `springdoc:` block if there are none. Comment each setting with the R-n it comes from (R-2, R-4, R-7, R-8, R-10)
- [X] T005 [P] In src/main/java/…/jo/config/ApiPaths.java:
  - add `HEALTH_LIVENESS = "/health/liveness"`, `HEALTH_READINESS = "/health/readiness"`, `INFO = "/info"` and `PROMETHEUS = "/prometheus"`, each with a Javadoc saying the framework serves it (016) and that it is unauthenticated and exempt from correlation IDs;
  - rewrite `PLATFORM_HEALTH`'s Javadoc: from 016 the framework serves `/health` with `{"status":"UP"}`, and the Jenkins post-deploy check still polls it (014 research R-15, 016 R-3).
- [X] T006 [P] Write the failing unit test src/test/java/…/jo/config/ManagementEndpointConfigTest.java. Assert that the `EndpointMediaTypes` bean's produced and consumed lists are exactly `application/json`, then `application/vnd.spring-boot.actuator.v3+json`, then `application/vnd.spring-boot.actuator.v2+json`, in that order (R-6, FR-027)
- [X] T007 Create src/main/java/…/jo/config/ManagementEndpointConfig.java, a `@Configuration` with one `@Bean EndpointMediaTypes endpointMediaTypes()` that builds the list from `MediaType.APPLICATION_JSON_VALUE` and `ApiVersion.V3/V2.getProducedMimeType()`, and uses it for both arguments. Add a class Javadoc citing FR-027 and R-6. T006 then passes (depends on T006)
- [X] T008 [P] Extend src/test/java/…/jo/filters/CorrelationIdFilterTest.java:
  - a parameterised case over `/health/liveness`, `/health/readiness`, `/info` and `/prometheus`: no `X-Correlation-Id` is generated, and a sent one is not echoed (FR-008, EC-003);
  - a parameterised case over `/health/anything`, `/info/x`, `/prometheus/x` and `/actuator/health`: each still gets a correlation ID, so the exemption is exact-path only.

  Keep the existing `/health` and `/api/v1/healthcheck` cases unchanged. Run it and see the new exempt cases fail
- [X] T009 In src/main/java/…/jo/filters/CorrelationIdFilter.java, extend `HEALTH_PATHS` to `Set.of(ApiPaths.HEALTHCHECK, ApiPaths.PLATFORM_HEALTH, ApiPaths.HEALTH_LIVENESS, ApiPaths.HEALTH_READINESS, ApiPaths.INFO, ApiPaths.PROMETHEUS)`. Keep it a code constant (Principle X; plan Constitution Check), and update its comment to name 016 FR-008. T008 then passes (depends on T005, T008)
- [X] T010 [P] Extend src/test/java/…/jo/filters/BearerTokenAuthenticationFilterTest.java with a parameterised case over `/health/liveness`, `/health/readiness`, `/info` and `/prometheus`. For each, the filter passes the request on, with no `Authorization` header and with an invalid one (FR-007, EC-002). No main-code change is expected: the filter protects only `/api/`
- [X] T011 In a new src/main/java/…/jo/config/OperationalOpenApiConfig.java (a separate class rather than growing OpenApiConfig, amended in implementation), add an `OpenApiCustomizer` bean, `operationalEndpointsCustomizer`, that:
  - renames the springdoc-generated `Actuator` tag to `Platform` (adding a `Platform` tag description: "Unauthenticated operational endpoints: health, build information and metrics. Outside the E-Links contract.");
  - removes any `security` requirement from operations on the six operational paths.

  The per-endpoint documentation is added by the story phases (R-10)
- [X] T012 Run `./gradlew check -PskipOwasp`. Everything must pass with no existing test changed except T008 and T010's additions: `/health` still returns `{"status":"ok"}`, because nothing is exposed yet. Record the result under `## Implementation notes` in specs/016-platform-info-metrics/plan.md

**Checkpoint**: Foundation ready. The libraries are in and build and git details are in the jar, but no new endpoint is reachable.

---

## Phase 3: User Story 1 - Operator sees exactly what is deployed (Priority: P1) 🎯 MVP

**Goal**: `GET /info` returns the build and git details recorded in the jar (FR-001 to FR-003, FR-026, FR-027).

**Independent Test**: Build from a git checkout, start the service, and call `GET /info` with no credentials. It returns `200` `application/json` with `build` (name `ctam-jomockapi`, version `0.0.1`, time, artifact, group) and `git` (branch, 7-character `commit.id` equal to `git rev-parse --short=7 HEAD`, `commit.time`), and nothing else.

### Tests for User Story 1 ⚠️ (write first; they must fail before T016)

- [X] T013 [P] [US1] Write src/integrationTest/java/…/jo/InfoEndpointIntegrationTest.java (MockMvc, full context):
  - AC-001: `GET /info` with no `Authorization` returns `200`. Top-level keys are exactly `build` and `git` (or `build` alone if the test JVM has no `git.properties`; assert on whichever the classpath provides). `build` keys are exactly `name`, `artifact`, `group`, `version` and `time`, with `name` = `artifact` = `ctam-jomockapi`, `group` = `uk.gov.hmcts.ctam.jo`, `version` = `0.0.1` and `time` a parseable ISO-8601 instant. `git` keys are exactly `branch` and `commit`, `commit` keys exactly `id` and `time`, and `commit.id` matches `^[0-9a-f]{7}$`.
  - AC-003, FR-009: the serialised body contains none of `test-token`, `local-dev-token`, `password`, `secret`, `JO_SECURITY`, `/Users/`, `/mnt/`, `java.version` or `os.name`.
  - FR-027: the content type is `application/json` for no `Accept`, `*/*`, `application/json` and Postman's `application/json, text/plain, */*`; the vendor type for `Accept: application/vnd.spring-boot.actuator.v3+json`; and `406` with the shared error body (`assertErrorBody`, `ContractMessages.NOT_ACCEPTABLE`) for `text/html`.
  - FR-007, EC-002: `200` with an invalid and with a valid bearer token.
  - FR-008, EC-003: no `X-Correlation-Id` header, even when one is sent.
  - FR-012, AC-011: `POST`, `PUT`, `PATCH` and `DELETE` `/info` return `405` with the shared error body (`ContractMessages.METHOD_NOT_ALLOWED`) and `Allow: GET`.
- [X] T014 [P] [US1] Write src/functionalTest/java/…/jo/InfoEndpointFunctionalTest.java over real HTTP through `ReferenceDataHttp`:
  - `GET /info` with no token returns `200` `application/json`;
  - `build.version` is `0.0.1`;
  - when the build directory's `resources/main/git.properties` exists, `git.commit.id` equals the `git.commit.id.abbrev` value in it (AC-002, read from the classpath resource `git.properties`).

  Like every functional scenario, it must also pass against a deployed copy through `TestTarget`
- [X] T015 [P] [US1] EC-001 (a build with no git checkout) can't be tested in-process, because the test JVM always runs from the checkout. Add step 1a to specs/016-platform-info-metrics/quickstart.md: export the source with `git archive HEAD | tar -x -C <tmp dir>`, run `./gradlew bootJar` there (it must succeed), start the jar on a spare port, and check that `GET /info` has `build` and no `git` key. T055 runs this step

### Implementation for User Story 1

- [X] T016 [US1] In src/main/resources/application.yml, set `management.endpoint.info.access: read-only` (exposure rule). T013 and T014 then pass (depends on T013, T014)
- [X] T017 [P] [US1] Create the documentation-only records src/main/java/…/jo/domain/BuildInfoResponse.java (`build`, `git`), `BuildInfoResponse.Build` (`name`, `artifact`, `group`, `version`, `time`), `BuildInfoResponse.Git` (`branch`, `commit`) and `BuildInfoResponse.Commit` (`id`, `time`), all `String`, with `@Schema` descriptions and examples taken from contracts/operational-endpoints.md. The Javadoc says they describe `/info` in OpenAPI and are never instantiated by the service (R-10, Principle VIII)
- [X] T018 [US1] Write src/integrationTest/java/…/jo/OperationalOpenApiContractTest.java for `/info` only, reading `/v3/api-docs` as `ReferenceDataOpenApiContractTest` does. `GET /info`:
  - has tag `Platform`, summary "Build information", and no `security`;
  - its `200` response references a `BuildInfoResponse` schema with properties `build` and `git` and an example;
  - no non-GET operation exists on `/info`.

  The test fails before T019
- [X] T019 [US1] In src/main/java/…/jo/config/OperationalOpenApiConfig.java's `operationalEndpointsCustomizer`, document `GET /info`: summary "Build information", a description naming FR-001's fields, and a `200` response with the `BuildInfoResponse` schema (registered through `ModelConverters`, as the existing customisers register schemas) and the example from the contract. T018 then passes (depends on T017, T018)
- [X] T020 [US1] In postman/ctam-jomockapi.postman_collection.json:
  - rename the `Healthcheck` folder to `Health and platform`;
  - add `GET /info - build information`, with no auth and the URL `{{baseUrl}}/info`, whose tests check status `200`, a content type including `application/json`, `build.name` = `ctam-jomockapi`, `build.version` = `0.0.1`, a `build.time` string, a `git.commit.id` of 7 hex characters if `git` is present, no `X-Correlation-Id` header, and top-level keys only from `build` and `git`.

  Use only environment variables (Principle XVII)
- [X] T021 [US1] In src/smokeTest/java/…/jo/DeploymentSmokeTest.java, add `infoNamesTheBuild()`: `GET /info` with no token returns `200`, and `build.name` is `ctam-jomockapi` (FR-018). In src/smokeTest/java/…/jo/HealthcheckSmokeTest.java, add `infoRespondsWithinOneSecond()`, modelled on `healthcheckRespondsWithinOneSecond()` (SC-004)

**Checkpoint**: `/info` works on its own. US1 is deliverable: run quickstart step 3's `/info` lines.

---

## Phase 4: User Story 3 - Nothing else changes (Priority: P1)

**Goal**: No other management capability is reachable, and every existing route behaves as before (FR-011 to FR-015, FR-025, AC-008 to AC-011, AC-016). This phase writes the guards. US2 and US4 extend them when they expose their endpoints.

**Independent Test**: Run the existing suites, the Postman collection and the smoke tests unchanged, then request each management path in AC-010. Each returns the service's ordinary `404`.

### Tests for User Story 3 ⚠️

- [X] T022 [P] [US3] Write src/integrationTest/java/…/jo/ManagementExposureIntegrationTest.java:
  - a `@ParameterizedTest` over every path in contracts/operational-endpoints.md § Blocked paths except the `/health/…` ones (US4 adds them in T041), plus `/`. Each returns `404` with the shared error body (`ContractMessages.RESOURCE_NOT_FOUND`), `application/json` and an `X-Correlation-Id`, and never a `3xx` or a body containing `_links` (FR-011, AC-010, EC-004, EC-011);
  - the same paths with `POST` return `404` or `405`, never `200` or `204`, and `/shutdown` doesn't stop the context (the context is still running afterwards);
  - `GET /api/v1/healthcheck` returns exactly `{"status":"ok"}`, with no correlation ID, and needs no token (AC-008, FR-013).
- [X] T023 [P] [US3] Write src/functionalTest/java/…/jo/ManagementExposureFunctionalTest.java over real HTTP with the same path list as T022, through `ReferenceDataHttp.send`: each returns `404` with the shared error body (AC-010, SC-005)
- [X] T024 [P] [US3] Write src/integrationTest/java/…/jo/OperationalLoggingIntegrationTest.java. Use the same log capture as src/integrationTest/java/…/jo/LoggingIntegrationTest.java (read it first and reuse its appender set-up). `GET /info` and `GET /api/v1/healthcheck` produce no new log event at `INFO` or above (FR-015, EC-009)

### Implementation for User Story 3

- [X] T025 [US3] Run T022 to T024. They are expected to pass with no main-code change, because Phase 2's `access.default: none` and the exposure list already close every other endpoint (R-2). If any path doesn't return the shared `404`, fix the configuration in src/main/resources/application.yml, not by adding code, and record why in research.md
- [X] T026 [US3] In src/smokeTest/java/…/jo/DeploymentSmokeTest.java, add `managementPathsAreNotExposed()`. `GET /env`, `GET /actuator`, `GET /actuator/health` and `GET /heapdump` each return `404` (FR-018)
- [X] T027 [US3] In postman/ctam-jomockapi.postman_collection.json's `Health and platform` folder, add `GET /env - not exposed` and `GET /actuator - not exposed`. Each test checks status `404` and the shared error body's `error`, `timestamp` and `traceId` fields, like the collection's existing not-found request
- [X] T028 [US3] Run `./gradlew check -PskipOwasp`. Every existing test must pass unchanged (AC-009, FR-014, SC-003)

**Checkpoint**: The guards are in place. Only `/info` is newly reachable.

---

## Phase 5: User Story 2 - Platform tooling scrapes service metrics (Priority: P2)

**Goal**: `GET /prometheus` returns Prometheus text with JVM, process and HTTP metrics, every series labelled `application="ctam-jomockapi"`, and only route templates or fixed values in `uri` (FR-004 to FR-006, FR-010).

**Independent Test**: Make a few successful and failing API requests, then call `GET /prometheus` with no credentials. The response is `200` `text/plain;version=0.0.4`, contains `jvm_memory_used_bytes`, `jvm_gc_pause_seconds`, `jvm_threads_live_threads`, `process_cpu_usage`, `process_uptime_seconds` and `http_server_requests_seconds_count`, and has no caller-supplied value in any label.

### Tests for User Story 2 ⚠️ (write first; they must fail before T031)

- [X] T029 [P] [US2] Write src/integrationTest/java/…/jo/PrometheusEndpointIntegrationTest.java:
  - AC-004: no `Authorization` and no `Accept` returns `200` with a content type starting `text/plain` and containing `version=0.0.4`. `Accept: */*` gives the same. `application/json` and `text/html` return `406` with the shared error body.
  - AC-005, FR-005: after one request, the body has `# TYPE` lines for `jvm_memory_used_bytes`, `jvm_gc_pause_seconds`, `jvm_threads_live_threads`, `process_cpu_usage`, `process_uptime_seconds` and `http_server_requests_seconds`.
  - FR-006: every non-comment line contains `application="ctam-jomockapi"`.
  - AC-006, AC-007, FR-010: make these requests first (with `TestTokens.BEARER_TOKEN` where needed):
    - `GET /api/v1/people/<a random UUID>` (404);
    - `GET /api/v1/people/not-a-uuid` (400);
    - `GET /api/v1/reference_data/appointment_titles` (200);
    - `GET /api/v1/reference_data/zzz-<random>` (400);
    - the same with no token (401);
    - 20 `GET /scan-<random>` (404).

    Then `http_server_requests_seconds_count` has a series for `uri="/api/v1/people/{id}"` and `uri="/api/v1/reference_data/{attribute_name}"`. No line contains any of the random values or `not-a-uuid`. Every `uri` value is a template, `UNKNOWN`, `/**` or one of the operational paths.
  - EC-005, SC-006: the number of distinct `http_server_requests_seconds_count` series after a further 200 random unknown paths is the same as before them.
  - FR-007, FR-008, FR-012: no `401` with an invalid token; no `X-Correlation-Id`; `POST /prometheus` returns `405` with the shared error body.
- [X] T030 [P] [US2] Write src/functionalTest/java/…/jo/PrometheusEndpointFunctionalTest.java over real HTTP. `GET /prometheus` with no token returns `200` `text/plain`, contains `process_uptime_seconds{application="ctam-jomockapi"`, and every line is either a comment (`# HELP`/`# TYPE`) or matches `^[a-zA-Z_:][a-zA-Z0-9_:]*(\{.*\})? \S+$` (SC-002: parseable text)

### Implementation for User Story 2

- [X] T031 [US2] In src/main/resources/application.yml, set `management.endpoint.prometheus.access: read-only` (exposure rule). T029 and T030 then pass (depends on T029, T030)
- [X] T032 [US2] Extend src/integrationTest/java/…/jo/OperationalOpenApiContractTest.java. `GET /prometheus` has tag `Platform`, summary "Prometheus metrics", no `security`, a `200` response with `text/plain` content and an example starting `# HELP`, and the optional query parameters `includedNames` and `format` (R-8). The test fails before T033
- [X] T033 [US2] In src/main/java/…/jo/config/OperationalOpenApiConfig.java's `operationalEndpointsCustomizer`, document `GET /prometheus`:
  - summary "Prometheus metrics";
  - a description naming FR-005's metric families, the `application` label and DF-14 (nothing scrapes it yet);
  - descriptions for `includedNames` and `format`;
  - a `200` `text/plain` example taken from the contract.

  T032 then passes (depends on T032)
- [X] T034 [US2] Extend src/integrationTest/java/…/jo/ManagementExposureIntegrationTest.java and src/functionalTest/java/…/jo/ManagementExposureFunctionalTest.java to keep `/prometheus/anything` in the blocked list. Run both: they still pass with `prometheus` exposed
- [X] T035 [US2] In postman/ctam-jomockapi.postman_collection.json's `Health and platform` folder, add `GET /prometheus - metrics`, with no auth and the header `Accept: text/plain`. Its tests check status `200`, a content type starting `text/plain`, a body containing `jvm_memory_used_bytes`, `process_uptime_seconds` and `application="ctam-jomockapi"`, and no `X-Correlation-Id`
- [X] T036 [US2] In src/smokeTest/java/…/jo/DeploymentSmokeTest.java, add `prometheusServesMetrics()`: `GET /prometheus` with no token returns `200` and contains `process_uptime_seconds` (FR-018). In src/smokeTest/java/…/jo/HealthcheckSmokeTest.java, add `prometheusRespondsWithinOneSecond()` (SC-004)

**Checkpoint**: `/info` and `/prometheus` work, and the US3 guards still pass.

---

## Phase 6: User Story 4 - Monitoring checks health the standard HMCTS way (Priority: P2)

**Goal**: `/health`, `/health/liveness` and `/health/readiness` return exactly `{"status":"UP"}` (or `503` with `OUT_OF_SERVICE`/`DOWN`), and other `/health/*` paths return the shared `404`. `/health` moves from the controller to the framework (FR-020 to FR-024, FR-027, AC-008's `/health` part, AC-012 to AC-016).

**Independent Test**: Call the three health paths with no credentials: each returns `200` `application/json` `{"status":"UP"}` and nothing else. Mark readiness as refusing traffic, and `/health/readiness` returns `503` `{"status":"OUT_OF_SERVICE"}`. `/health/diskSpace` returns the shared `404`.

### Tests for User Story 4 ⚠️ (write first; they must fail before T042)

- [X] T037 [P] [US4] Write the unit test src/test/java/…/jo/filters/HealthStatusOnlyAdviceTest.java:
  - `supports` returns `true`;
  - `beforeBodyWrite` turns a `SystemHealthDescriptor` and a `CompositeHealthDescriptor` (built with test data that includes components and groups) into `new HealthResponse("UP")`, and an `IndicatedHealthDescriptor` with `Status.OUT_OF_SERVICE` into `HealthResponse("OUT_OF_SERVICE")`;
  - any other body (a `String`, a `HealthResponse`, an `ErrorResponse`, `null`) is returned unchanged, as the same instance (R-4).

  Construct the descriptors through their public constructors or factory methods in Spring Boot 4.1.1's `org.springframework.boot.health.actuate.endpoint`. If none is public, mock `HealthDescriptor` with Mockito
- [X] T038 [P] [US4] Write the unit test src/test/java/…/jo/filters/UnknownHealthPathFilterTest.java with `MockHttpServletRequest`, `MockHttpServletResponse` and `MockFilterChain`:
  - `/health/diskSpace`, `/health/ping`, `/health/anything`, `/health/liveness/x` and `/health/` each get `sendError(404)`, with the chain not called (FR-024);
  - `/health`, `/health/liveness`, `/health/readiness`, `/healthz`, `/healthcheck`, `/api/v1/healthcheck` and `/info` reach the chain untouched.

  Paths are read through `RequestPaths.path()`, as the other filters read them (R-5)
- [X] T039 [P] [US4] Write src/integrationTest/java/…/jo/HealthEndpointsIntegrationTest.java:
  - AC-012, FR-020, FR-022, SC-008: for each of `/health`, `/health/liveness` and `/health/readiness`, with no `Authorization`, the response is `200`, `application/json`, and the body is exactly `{"status":"UP"}` (string equality after JSON parse: one field). `Accept: application/vnd.spring-boot.actuator.v3+json` gives the vendor type with the same body. `text/html` returns `406` with the shared error body (FR-027).
  - AC-013, FR-023: publish `AvailabilityChangeEvent.publish(context, ReadinessState.REFUSING_TRAFFIC)`. `/health/readiness` and `/health` return `503` `{"status":"OUT_OF_SERVICE"}`, `/health/liveness` stays `200` `UP`, and `/api/v1/healthcheck` still returns `200` `{"status":"ok"}` (SC-007).
  - FR-023: publish `LivenessState.BROKEN`. `/health/liveness` and `/health` return `503` `{"status":"DOWN"}`.
  - Restore `ACCEPTING_TRAFFIC` and `CORRECT` in an `@AfterEach`, and mark the class `@DirtiesContext` so no other test sees a changed state (R-12).
  - AC-014, FR-021: with every state `UP`, no body contains `components`, `details`, `groups` or `diskSpace`.
  - FR-007, FR-008: `200` with an invalid token, and no `X-Correlation-Id` on any of the three paths.
  - FR-012, AC-011: `POST /health`, `POST /health/liveness` and `POST /health/readiness` return `405` with the shared error body and `Allow: GET`.
  - AC-015, FR-024: `/health/diskSpace`, `/health/ping` and `/health/anything` return `404` with the shared error body (`ContractMessages.RESOURCE_NOT_FOUND`), `application/json` and an `X-Correlation-Id`.
- [X] T040 [P] [US4] Write src/functionalTest/java/…/jo/HealthEndpointsFunctionalTest.java over real HTTP. Each of the three paths returns `200` with the body exactly `{"status":"UP"}` and no `X-Correlation-Id`, and `/health/diskSpace` returns `404` with the shared error body
- [X] T041 [US4] Add `/health/anything`, `/health/diskSpace` and `/health/ping` to the blocked-path lists in src/integrationTest/java/…/jo/ManagementExposureIntegrationTest.java and src/functionalTest/java/…/jo/ManagementExposureFunctionalTest.java

### Implementation for User Story 4

- [X] T042 [US4] Create src/main/java/…/jo/filters/HealthStatusOnlyAdvice.java: `@ControllerAdvice`, `implements ResponseBodyAdvice<Object>`. `supports` returns `true`. `beforeBodyWrite` returns `new HealthResponse(health.getStatus().getCode())` when the body is an `org.springframework.boot.health.actuate.endpoint.HealthDescriptor`, and the body unchanged otherwise. Its Javadoc cites FR-022, R-4 and why: Spring Boot 4.1.1 always lists `groups` on `/health` and has no setting to hide them. T037 then passes (depends on T037)
- [X] T043 [US4] Create src/main/java/…/jo/filters/UnknownHealthPathFilter.java: `@Component`, `@Order(Ordered.HIGHEST_PRECEDENCE + 20)` (after the correlation and authentication filters), `extends OncePerRequestFilter`. For a path starting `/health/` that is neither `ApiPaths.HEALTH_LIVENESS` nor `ApiPaths.HEALTH_READINESS`, it calls `response.sendError(HttpServletResponse.SC_NOT_FOUND)` and returns, so `JsonErrorController` renders the shared `404`. Every other request continues down the chain. Its Javadoc cites FR-024, R-5 and Principle IX. T038 then passes (depends on T038)
- [X] T044 [US4] Remove `platformHealth()` and its `ApiPaths.PLATFORM_HEALTH` mapping from src/main/java/…/jo/controllers/HealthcheckController.java, keeping `healthcheck()` unchanged (R-3). Delete `platformHealthCheckGivesTheSameBodyWithoutTokenOrCorrelationId` from src/test/java/…/jo/controllers/HealthcheckControllerTest.java: T039 covers it at integration level (R-15)
- [X] T045 [US4] In src/main/resources/application.yml, set `management.endpoint.health.access: read-only` (exposure rule). T039, T040 and T041 then pass (depends on T039 to T044)
- [X] T046 [US4] Update the tests that pin `/health`'s old body, changing only the expected value from `ok` to `UP`, as FR-019 allows. Leave every other assertion as it is:
  - src/functionalTest/java/…/jo/ReferenceDataFunctionalTest.java, `platformHealthCheckNeedsNoTokenAndAnswersLikeTheHealthcheck`: expected body `{"status":"UP"}`. Rename it `platformHealthCheckNeedsNoTokenAndIsUp`;
  - src/smokeTest/java/…/jo/DeploymentSmokeTest.java, `platformHealthCheckIsUp`: `status` is `UP`;
  - src/test/java/…/jo/filters/BearerTokenAuthenticationFilterTest.java line ~81 and src/test/java/…/jo/filters/CorrelationIdFilterTest.java line ~123: these unit tests use a stub chain, so if they assert an `ok` body, change it to whatever their stub writes. If they only assert pass-through and headers, leave them unchanged.
- [X] T047 [US4] Move the `/health` OpenAPI check from src/integrationTest/java/…/jo/ReferenceDataOpenApiContractTest.java (delete `openApiDocumentsThePlatformHealthCheckWithTheSameResponse`) to src/integrationTest/java/…/jo/OperationalOpenApiContractTest.java. For each of `/health`, `/health/liveness` and `/health/readiness`, check:
  - tag `Platform` and no `security`;
  - the summaries "Platform health check", "Liveness" and "Readiness";
  - a `200` response whose schema is the same `HealthResponse` reference as `/api/v1/healthcheck`'s, with an example `{"status":"UP"}`;
  - a `503` response with the `HealthResponse` schema and examples `OUT_OF_SERVICE` (readiness, `/health`) and `DOWN` (liveness, `/health`).

  The test fails before T048 (FR-016)
- [X] T048 [US4] In src/main/java/…/jo/config/OperationalOpenApiConfig.java's `operationalEndpointsCustomizer`:
  - replace springdoc's generated `/health` operation documentation;
  - add `GET /health/liveness` and `GET /health/readiness` path items, which springdoc doesn't generate (R-10);
  - give all three the summaries, `HealthResponse` schema, `200` and `503` examples, and descriptions from contracts/operational-endpoints.md. `/health`'s description says the Jenkins post-deploy check polls it and that 016 changed its body from `ok` to `UP`.

  T047 then passes (depends on T047)
- [X] T049 [US4] In postman/ctam-jomockapi.postman_collection.json's `Health and platform` folder:
  - change `GET /health - platform health check`'s test to expect `{"status":"UP"}`;
  - add `GET /health/liveness - up` and `GET /health/readiness - up` (status `200`, `application/json`, body exactly `{"status":"UP"}`, no `X-Correlation-Id`);
  - add `GET /health/diskSpace - not exposed` (`404` and the shared error fields).
- [X] T050 [US4] In src/smokeTest/java/…/jo/DeploymentSmokeTest.java, add `livenessAndReadinessAreUp()`: `/health/liveness` and `/health/readiness` return `200` with `status` `UP` (FR-018). In src/smokeTest/java/…/jo/HealthcheckSmokeTest.java, add `healthEndpointsRespondWithinOneSecond()` (SC-004)

**Checkpoint**: All four stories work. `/health` returns `UP` and the probes still use `/api/v1/healthcheck` (until amendment 3 moved them to `/health/readiness` and `/health/liveness`, D-9).

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Documentation, the full quality gate with the vulnerability scan, and validation on preview and AAT.

- [X] T051 [P] Update README.md:
  - add an "Operational endpoints" section listing `/health`, `/health/liveness`, `/health/readiness`, `/info` and `/prometheus`, linking specs/016-platform-info-metrics/contracts/operational-endpoints.md;
  - change every `/health` example and description from `{"status":"ok"}` to `{"status":"UP"}`;
  - note that the probes still use `/api/v1/healthcheck`, and note DF-14.
- [X] T052 [P] Update CLAUDE.md:
  - add a `016-platform-info-metrics — implemented` entry to "Current repo state", in the style of the others: what it serves, the four small classes and why, the exposure and closed-by-default configuration, `/health`'s new body, unchanged probes and chart, and DF-14 open;
  - in the 014 entry, change "same `{"status":"ok"}`" to say 016 changed `/health`'s body to `{"status":"UP"}`.
- [X] T053 [P] In specs/014-jenkins-preview-deployment/spec.md, add a note under FR-024 (do not rewrite FR-024): "Superseded in part by 016 (2026-12-15): `/health` is now served by Spring Boot Actuator and returns `{"status":"UP"}`; path, open access and correlation-ID exemption are unchanged." Leave charts/ctam-jomockapi/values.yaml unchanged (FR-013). No comment there quotes `ok`, but lines 6–7 ("The service has no Actuator … the chart's defaults don't exist here") become stale. Changing them is a chart change, which needs a `Chart.yaml` version bump, so it is left for the user to decide (analysis finding I2)
- [X] T054 Run `./gradlew check` **without** `-PskipOwasp` (R-1, FR-019). If the scan reports a CVE in a new library (`micrometer-*`, `prometheus-metrics-*`, `HdrHistogram`, `spring-boot-actuator*`, `spring-boot-health`), first try a managed version override in build.gradle, as the Tomcat override does. Only if none exists, add a suppression in the project's existing OWASP suppression file, with the CVE, the reason and a review date, and record it in research.md. The coverage gate (90% lines, 80% branches) must hold. Record the test counts and coverage against T001's baseline under `## Implementation notes` in specs/016-platform-info-metrics/plan.md
- [X] T055 Run specs/016-platform-info-metrics/quickstart.md steps 1 to 6 locally, including the no-git build from T015, and `npx newman run` with the local environment. Record each result under `## Implementation notes` in plan.md
- [ ] T056 After the pull request's Jenkins build:
  - confirm the post-deploy `/health` check passed at its first successful attempt (SC-009, AC-016), and that `smoke` and `functional` passed on preview;
  - read `/info` on the preview copy and record its `git.branch` value under `## Implementation notes` in plan.md;
  - if `git.branch` is `HEAD` rather than the pull request's branch, set `gitProperties { branch = System.getenv('BRANCH_NAME') }` when `BRANCH_NAME` is set, in build.gradle, and rebuild (R-7).

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none.
- **Foundational (Phase 2)**: after Setup. **Blocks every story.**
- **US1 (Phase 3, P1)**: after Phase 2. The MVP.
- **US3 (Phase 4, P1)**: after Phase 2. Its guard tests can be written alongside US1. T025 and T028 run after US1's T016, so `/info` is exposed when the guards are checked.
- **US2 (Phase 5, P2)**: after Phase 2, and after US3's T022 and T023 exist, because T034 extends them.
- **US4 (Phase 6, P2)**: after Phase 2, and after US3's guard tests exist, because T041 extends them. T045 sets the final exposure list, so if US2 isn't done yet, leave `prometheus` out and add it in T031.
- **Polish (Phase 7)**: after every story.

### Shared files (tasks touching them are never [P] with each other)

| File | Tasks |
|---|---|
| src/main/resources/application.yml | T004, T016, T031, T045 |
| src/main/java/…/jo/config/OperationalOpenApiConfig.java | T011, T019, T033, T048 |
| src/integrationTest/java/…/jo/OperationalOpenApiContractTest.java | T018, T032, T047 |
| postman/ctam-jomockapi.postman_collection.json | T020, T027, T035, T049 |
| src/smokeTest/java/…/jo/DeploymentSmokeTest.java | T021, T026, T036, T046, T050 |
| src/smokeTest/java/…/jo/HealthcheckSmokeTest.java | T021, T036, T050 |
| ManagementExposure integration and functional tests | T022, T023, T034, T041 |
| specs/016-platform-info-metrics/plan.md (Implementation notes) | T001, T012, T054, T055, T056 |

### Within each story

The tests are written first and seen to fail. Then come the main code and configuration, then the OpenAPI test and the customiser, then Postman and smoke.

## Parallel Examples

```text
# Phase 2, after T003 and T004:
T005 ApiPaths constants · T006 ManagementEndpointConfigTest · T008 CorrelationIdFilterTest · T010 BearerTokenAuthenticationFilterTest

# US1 tests:
T013 InfoEndpointIntegrationTest · T014 InfoEndpointFunctionalTest · T017 BuildInfoResponse

# US3 tests (can run alongside US1):
T022 ManagementExposureIntegrationTest · T023 ManagementExposureFunctionalTest · T024 OperationalLoggingIntegrationTest

# US2 tests:
T029 PrometheusEndpointIntegrationTest · T030 PrometheusEndpointFunctionalTest

# US4 tests:
T037 HealthStatusOnlyAdviceTest · T038 UnknownHealthPathFilterTest · T039 HealthEndpointsIntegrationTest · T040 HealthEndpointsFunctionalTest

# Polish:
T051 README · T052 CLAUDE.md · T053 014 spec note and chart comments
```

## Implementation Strategy

### MVP first (US1 + US3)

1. Phases 1 and 2: the libraries and build details are in and nothing is newly exposed (T012 green).
2. Phase 3: `/info` is live. This answers "which commit is deployed?" (SC-001).
3. Phase 4: the guards prove nothing else opened up and nothing else changed.
4. **Stop and validate**: run `./gradlew check -PskipOwasp` and quickstart step 3's `/info` lines. This increment could ship on its own.

### Incremental delivery

5. Phase 5 (US2): `/prometheus`. The guards still pass.
6. Phase 6 (US4): the health endpoints and the `/health` takeover. This is the only step that changes an existing response (`ok` → `UP`), so it's the one to watch on the first Jenkins run (T056).
7. Phase 7: documentation, the full `check` with OWASP, then the preview and AAT checks.
