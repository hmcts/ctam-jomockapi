# Implementation Plan: Deleted API

**Branch**: `018-deleted-api` | **Date**: 2026-12-22 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/018-deleted-api/spec.md`

**Note**: This template is filled in by the `/speckit-plan` command; its definition describes the execution workflow.

## Summary

This feature serves `GET /api/v1/deleted`, the E-Links "Get deleted" route under the "People" tag. It is a paginated search for synthetic office holders whose records have been deleted, filtered by `deleted_since` on `deleted_on`. It closes the last half of 013's DF-11, so every People-tag route is served.

**Approach**: Everything shared comes from 013 and 017 (research R1):
- **Reused unchanged:**
  - the query-parameter parser, whose messages already take the parameter's name;
  - the paginator and its pagination block;
  - the declared-parameters interceptor, which needs only the new path registered;
  - 017's `FixtureShape` and `FixtureRuleException`, and strict fixture JSON;
  - the shared exceptions, the bearer and correlation-ID filters, and 017's `PEOPLE_TAG` constants.
- **Extended:** three one-line wiring changes: `ApiPaths`, `WebConfig` and `OpenApiConfig.isDocumentedHere`.
- **New:** a small vertical slice mirroring 017's: controller, service, mapper, two response records, one fixture record, a repository with its validator, properties and the fixture.

**Identity**: the record has no `id` or `per_id`, so `personal_code`, compared as exact text, is its identity for uniqueness, the clash check, the tie-break and start-up messages (R2; Clarifications Q2).

**Data**: 40 synthetic records (Clarifications Q3; R5; data-model.md § 3). `personal_code` runs 7100001 upward in steps of 7, disjoint from the office holders' and leavers' ranges. Every `deleted_on` falls between 2019 and 2025.

**Start-up**: the deleted repository depends on the People and leavers repositories. It validates its fixture (D-1 to D-7) and refuses to start if a record shares a `personal_code` with a configured office holder or leaver (Clarifications Q1; R3). The People and leavers loaders don't change.

**No new dependency, no refactor of existing code, no constitution change, no guard change** (R10).

## Technical Context

**Language/Version**: Java 25 (unchanged)

**Primary Dependencies**: Spring Boot 4.1.1, springdoc-openapi, Jackson 3, Lombok, MapStruct (all unchanged; `gradle.lockfile` untouched)

**Storage**: Classpath JSON fixtures loaded at start-up. New: `people/deleted.json`, 40 records, about 4 KB.

**Testing**: JUnit 5 and AssertJ in `test`, `integrationTest`, `functionalTest` and `smokeTest`; JaCoCo gate (90% lines, 80% branches); Checkstyle; newman for Postman.

**Target Platform**: Linux container (AKS preview and AAT via the existing chart, unchanged) and a local JVM.

**Project Type**: Single Spring Boot web service (mock API)

**Performance Goals**: SC-009. A default search (all 40 records on one page) meets p95 < 1 s by default and < 100 ms with `-Dperf.strict=true` (R6).

**Constraints**:
- **Nothing else changes** (FR-050, FR-037). Every existing response, golden file and OpenAPI path is byte-for-byte unchanged, and so is every People and leavers start-up message.
- **No dependence on the clock** (Principle V; FR-014).
- **No reference-data type name** appears in a deleted-route source file, comments included (FR-051; R10).
- **No real personal data:** the records carry only synthetic codes and dates.

**Scale/Scope**:
- **New:** 1 route, 2 response schemas, 40 records, 10 main classes.
- **Changed:** 3 existing classes, one line or constant each: `ApiPaths`, `WebConfig`, `OpenApiConfig`.
- **Refactored:** none.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design below.*

Checked against constitution v1.14.0.

| Principle | Assessment |
|---|---|
| I. Contract-First Development | **Pass.** The parameters, the four field names, their order and required flags follow the Swagger's "Get deleted" route; no field is added. The path is under the project's `/api/v1` base, as for People and leavers. Undocumented statuses are recorded as D-11. The inferred types are not deviations, because the Swagger states none. |
| II. Java Spring Boot Architecture | **Pass.** Laid out by layer: `DeletedController` (thin: binds strings, returns the DTO); `DeletedService` in `services/`; `FixtureDeletedRepository`, `DeletedRepository` and `DeletedDatasetValidator` in `repository/`; `DeletedRecord` in `entity/`; `DeletedResponse` and `DeletedApiResponse` in `domain/`; `DeletedMapper` in `mappers/`; `DeletedProperties` in `config/`. No feature sub-packages. Health is untouched. |
| III. Reuse Before Duplication | **Pass.** 013's parser, paginator, interceptor, strict JSON, formats and exceptions, and 017's `FixtureShape`, `FixtureRuleException` and tag constants, are reused unchanged (R1). |
| IV. Synthetic Data Only | **Pass.** Entirely synthetic, with no extract (FR-030). Coherent with 013 and 017: codes are disjoint, checked at start-up (D-7) and by the build test (DG-7). DF-11 is closed. |
| V. Deterministic Behaviour | **Pass.** The fixture and its order are fixed (text tie-break), and the clock is never read. Golden files, a repeated-request test and a test that moves the clock (SC-003) check it. |
| VI. Behavioural Fidelity | **Pass.** `deleted_since` filters genuinely, and paging works through the shared component. Undefined and repeated parameters are rejected (FR-015, FR-016). |
| VII. Generic Reference-Data Handling | **Pass.** Untouched. Deleted records name no reference-data type, so the guard needs no exception (R10). |
| VIII. Typed API Models | **Pass.** Two record DTOs and a Lombok entity, mapped by MapStruct. No `Map<String, Object>`. |
| IX. Centralised Validation and Error Handling | **Pass.** No new exception. Every error is an existing exception or framework path, handled by the single `GlobalExceptionHandler` in the shared shape. |
| X. Configuration Over Hard-Coding | **Pass.** The fixture location is configured as `jo.deleted.fixture` / `JO_DELETED_FIXTURE` (R4), and an empty fixture is supported. |
| XI. Testability | **Pass (planned).** Unit, controller, integration (OpenAPI contract, start-up, clock, `500`), functional (AC-001 to AC-024 and golden files) and smoke tests (R8). |
| XII. Simplicity and Maintainability | **Pass.** A linear filter over 40 sorted records, with no index or cache (R6). |
| XIII. Automated Quality Gates | **Pass (planned).** `-Werror`, Checkstyle, JaCoCo and OWASP are unchanged, and the new code is covered to the existing gate. |
| XIV. Observability & Traceability | **Pass.** The existing correlation-ID filter covers `/api/v1/deleted`. Rejections log the interceptor's sanitised names, never values. |
| XV. Security by Design | **Pass.** The route is behind the existing bearer filter (prefix `/api/`), and authentication is checked first (FR-003, AC-018). Nothing is relaxed. |
| XVI. Object-Oriented Design Discipline | **Pass.** Small single-purpose classes. The controller talks only to the service, and the validator is separate from the loader, as for People and leavers. |
| XVII. Postman Artifacts | **Pass (planned).** A "Deleted" folder of 21 requests with tests. Every environment file gains `deletedMidDate` (R9). |
| XVIII. API Contract and Swagger/OpenAPI | **Pass (planned).** The document is generated from annotations under the "People" tag, and the shared parts come from the extended customiser. `DeletedOpenApiContractTest` checks the document against actual responses (FR-053). |

**Non-principle checks**:
- **CLAUDE.md "Source of truth" rule**: there is no constitution conflict, so no amendment is needed. The three clarifications are spec decisions you made (spec Clarifications).
- **Earlier artefacts that become stale** (FR-055):
  - 013's spec: the DF-11 row's note changes from "deleted still open" to closed by 018;
  - 017's spec: the DF-11 row's "Deleted stays open" gets a closing note;
  - 013's contract gets a pointer to `contracts/deleted-api.md`;
  - the README's People and Leavers sections and their deferred items;
  - CLAUDE.md's "Current repo state" (013's and 017's entries say DF-11 is open for deleted).

**Result**: No violations. Nothing for Complexity Tracking.

**Post-design re-check (after Phase 1)**: Still passes. The design adds no dependency, layer, exception class or refactor. The People and leavers loaders are untouched (FR-037); `FixturePeopleRepositoryTest` and `FixtureLeaversRepositoryTest` pass unchanged to prove it. The deleted sources name no guard fragment (R10).

## Project Structure

### Documentation (this feature)

```text
specs/018-deleted-api/
├── plan.md                 # This file
├── research.md             # Phase 0: decisions R1–R10
├── data-model.md           # Phase 1: DTOs, fixture record, generation (DG-*) and start-up (D-*) rules
├── quickstart.md           # Phase 1: run and check guide
├── contracts/
│   └── deleted-api.md      # Phase 1: HTTP contract
├── checklists/
│   └── requirements.md     # From /speckit-specify
└── tasks.md                # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
src/main/java/uk/gov/hmcts/ctam/jo/
├── config/ApiPaths.java                         # + DELETED = "/api/v1/deleted"
├── config/DeletedProperties.java                # NEW: jo.deleted.fixture (R4)
├── config/WebConfig.java                        # + register DeclaredQueryParametersInterceptor for DELETED (R1)
├── config/OpenApiConfig.java                    # isDocumentedHere also matches DELETED (R1)
├── controllers/DeletedController.java           # NEW: searchDeleted, "People" tag (R7)
├── domain/DeletedResponse.java                  # NEW (data-model § 1)
├── domain/DeletedApiResponse.java               # NEW
├── entity/DeletedRecord.java                    # NEW (data-model § 2)
├── mappers/DeletedMapper.java                   # NEW (MapStruct)
├── repository/DeletedRepository.java            # NEW interface: findAll() in (deleted_on, personal_code) order
├── repository/FixtureDeletedRepository.java     # NEW: load, validate (needs PeopleRepository and LeaversRepository, R3), order
├── repository/DeletedDatasetValidator.java      # NEW: D-1 … D-7 (data-model § 4)
└── services/DeletedService.java                 # NEW: parse → filter → paginate → map (R6)

src/main/resources/
├── application.yml                              # + jo.deleted block (R4)
└── people/deleted.json                          # NEW: 40 records (data-model § 3)

src/test/java/uk/gov/hmcts/ctam/jo/              # R8: unit and @WebMvcTest
├── controllers/DeletedControllerTest.java       # NEW
├── services/DeletedServiceTest.java             # NEW
├── mappers/DeletedMapperTest.java               # NEW
├── domain/DeletedSerialisationTest.java         # NEW: exact keys, order and types
├── repository/FixtureDeletedRepositoryTest.java # NEW: every D-rule, and the held order incl. the text tie-break
├── repository/DeletedDatasetValidatorTest.java  # NEW: D-7 precedence with hand-built code sets
├── repository/DeletedFixtureRulesTest.java      # NEW: every DG-rule, incl. DG-7 against both other fixtures
├── config/DeletedPropertiesTest.java            # NEW
├── config/OpenApiConfigTest.java                # + deleted path gets the shared parts
└── testsupport/DeletedFixtures.java             # NEW: builders for small test datasets
src/test/resources/deleted/                      # NEW: empty, minimal and invalid fixtures for the D-rules

src/integrationTest/java/uk/gov/hmcts/ctam/jo/
├── DeletedOpenApiContractTest.java              # NEW
├── DeletedStartupIntegrationTest.java           # NEW: duplicate, clash with People, clash with leavers, empty
├── DeletedClockIndependenceIntegrationTest.java # NEW: SC-003
└── InternalFailureIntegrationTest.java          # + deleted route 500
src/integrationTest/resources/deleted/           # NEW: empty.json, invalid-duplicate.json, clash-office-holder.json, clash-leaver.json

src/functionalTest/java/uk/gov/hmcts/ctam/jo/
├── DeletedFunctionalTest.java                   # NEW: AC-001 … AC-024
└── testsupport/DeletedHttp.java                 # NEW
src/functionalTest/resources/golden/
├── deleted_default_page1.json                   # NEW (all 40)
└── deleted_per_page15_page3.json                # NEW (the last 10)

src/smokeTest/java/uk/gov/hmcts/ctam/jo/
├── DeletedSmokeTest.java                        # NEW: SC-009
└── DeploymentSmokeTest.java                     # + deletedRecordsAreServed (FR-056)
src/testFixtures/java/uk/gov/hmcts/ctam/jo/testsupport/
├── ContractMessages.java                        # + deleted_since messages
└── ContractPaths.java                           # + DELETED

postman/ctam-jomockapi.postman_collection.json   # + "Deleted" folder (R9)
postman/ctam-jomockapi*.postman_environment.json # + deletedMidDate in all four environments
README.md, CLAUDE.md                             # FR-055
specs/013-people-api/spec.md                     # DF-11 note: closed by 017 and 018
specs/013-people-api/contracts/people-api.md     # pointer to 018's contract
specs/017-leavers-api/spec.md                    # DF-11 row: deleted closed by 018
```

**Structure Decision**: The existing single Spring Boot project and layer-by-layer packages (Principle II). Deleted-route code sits beside the People and leavers code in the same layer packages. The chart, the Jenkinsfiles and the Dockerfile are unchanged: the route needs no new configuration in any deployed environment, because the fixture is on the classpath.

## Implementation order (for `/speckit-tasks`)

1. **Baseline:** run `./gradlew check -PskipOwasp` before any change, and record the counts.
2. **Data:**
   - `DeletedProperties` and the `jo.deleted` block;
   - `DeletedRecord`;
   - generate `deleted.json` with the throwaway script;
   - `DeletedFixtureRulesTest`, including DG-7;
   - pick `deletedMidDate` from the generated data.
3. **Loading, test-first:**
   - `DeletedDatasetValidator` and `FixtureDeletedRepository`, with the D-rules and their invalid fixtures;
   - the clash check against `PeopleRepository` and `LeaversRepository`.
4. **Serving:**
   - `DeletedResponse`, `DeletedApiResponse`, `DeletedMapper`, `DeletedService` and `DeletedController`;
   - the `ApiPaths`, `WebConfig` and `OpenApiConfig` wiring;
   - unit and controller tests.
5. **Suites:**
   - integration: contract, start-up, clock and `500`;
   - functional, with golden files;
   - smoke: latency, plus the deployment check.
6. **Artefacts:**
   - Postman folder and the four environments;
   - README and CLAUDE.md;
   - the DF-11 notes in 013's and 017's specs, and the pointer in 013's contract.
7. **Final gates:**
   - `check -PskipOwasp`;
   - `smokeTest -Dperf.strict=true`;
   - newman against `bootRun`;
   - the quickstart walk-through.

## Complexity Tracking

No violations to justify.
