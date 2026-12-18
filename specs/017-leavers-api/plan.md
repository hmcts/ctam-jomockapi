# Implementation Plan: Leavers API

**Branch**: `017-leavers-api` | **Date**: 2026-12-18 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/017-leavers-api/spec.md`

**Note**: This template is filled in by the `/speckit-plan` command; its definition describes the execution workflow.

## Summary

This feature serves `GET /api/v1/leavers`, the E-Links "Get leavers" route under the "People" tag. It is a paginated search for synthetic office holders who have left, filtered by `left_since` on `left_on`. It closes the leavers half of 013's DF-11; the deleted route stays open.

**Approach**: Almost everything comes from 013 (research R1):
- **Reused unchanged:**
  - the query-parameter parser, whose messages already take the parameter's name;
  - the paginator and its pagination block;
  - the declared-parameters interceptor, which needs only the new path registered;
  - strict fixture JSON;
  - the shared exceptions;
  - the bearer and correlation-ID filters.
- **Extended:**
  - three one-line wiring changes: `ApiPaths`, `WebConfig` and `OpenApiConfig.isDocumentedHere`;
  - one behaviour-preserving refactor: People's fixture shape check and array reader move into a shared `FixtureShape` (R2).
- **New:**
  - a small vertical slice: controller, service, mapper, two response records, one fixture record, a repository with its validator, properties and the fixture.

**Data**: 60 synthetic leavers (R5; data-model.md § 3).
- `per_id` is 800001–800060 and `personal_code` starts at 8100001, both disjoint from 013's ranges.
- Every `left_on` falls between 2019 and 2025, so on or before the People reference date (Clarifications Q3).
- Nobody is also a current office holder (Clarifications Q1).

**Start-up**: the leavers repository depends on the People repository. It validates its fixture (L-1 to L-8) and refuses to start if a leaver shares an `id`, `per_id` or `personal_code` with a configured office holder (Clarifications Q2; R3).

**No new dependency, no constitution change, no guard change** (R10).

## Technical Context

**Language/Version**: Java 25 (unchanged)

**Primary Dependencies**: Spring Boot 4.1.1, springdoc-openapi, Jackson 3, Lombok, MapStruct (all unchanged; `gradle.lockfile` untouched)

**Storage**: Classpath JSON fixtures loaded at start-up. New: `people/leavers.json`, 60 records, about 10 KB.

**Testing**: JUnit 5 and AssertJ in `test`, `integrationTest`, `functionalTest` and `smokeTest`; JaCoCo gate (90% lines, 80% branches); Checkstyle; newman for Postman.

**Target Platform**: Linux container (AKS preview and AAT via the existing chart, unchanged) and a local JVM.

**Project Type**: Single Spring Boot web service (mock API)

**Performance Goals**: SC-009. A default search and the whole dataset on one page (`per_page=60`) meet p95 < 1 s by default and < 100 ms with `-Dperf.strict=true` (R6).

**Constraints**:
- **Nothing else changes** (FR-050). Every existing response, golden file and OpenAPI path is byte-for-byte unchanged, and so is every People start-up message (R2).
- **No dependence on the clock** (Principle V; FR-014).
- **No reference-data type name** appears in a leavers source file (FR-051).
- **No real personal data:** the leavers carry only synthetic identifiers and dates.

**Scale/Scope**:
- **New:** 1 route, 2 response schemas, 60 records, 10 main classes, plus 2 moved out of the People loader (R2).
- **Changed:** 4 existing classes:
  - one-line wiring in `ApiPaths` and `WebConfig`;
  - `OpenApiConfig` gains the leavers path and two tag constants;
  - `PeopleController` uses those constants.
- **Refactored:** 2 classes, with no change in behaviour.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design below.*

Checked against constitution v1.14.0.

| Principle | Assessment |
|---|---|
| I. Contract-First Development | **Pass.** The parameters, field names, field order and required flags follow the Swagger's "Get leavers" route. The path is under the project's `/api/v1` base, as for People. Undocumented statuses are recorded as D-10. The inferred types are not deviations, because the Swagger states none. |
| II. Java Spring Boot Architecture | **Pass.** The code is laid out by layer: `LeaversController` (thin: binds strings, returns the DTO); `LeaversService` in `services/`; `FixtureLeaversRepository`, `LeaversRepository`, `LeaversDatasetValidator` and the shared `FixtureShape` in `repository/`; `LeaverRecord` in `entity/`; `LeaverResponse` and `LeaverApiResponse` in `domain/`; `LeaversMapper` in `mappers/`; `LeaversProperties` in `config/`. There are no feature sub-packages. Health is untouched. |
| III. Reuse Before Duplication | **Pass.** 013's parser, paginator, interceptor, strict JSON, formats and exceptions are reused unchanged (R1). The People shape check and array reader are extracted for sharing rather than copied (R2). |
| IV. Synthetic Data Only | **Pass.** The data is entirely synthetic, with no extract (FR-030). It is coherent with 013: identifiers are disjoint, checked at start-up (L-8) and by the build test (LG-8). DF-11 is closed for leavers. |
| V. Deterministic Behaviour | **Pass.** The fixture and its order are fixed, and the clock is never read. Golden files, a repeated-request test and a test that moves the clock (SC-003) check it. |
| VI. Behavioural Fidelity | **Pass.** `left_since` filters genuinely, and paging works through the shared component. Undefined and repeated parameters are rejected (FR-015, FR-016). |
| VII. Generic Reference-Data Handling | **Pass.** Untouched. Leavers name no reference-data type, so the guard needs no exception (R10). |
| VIII. Typed API Models | **Pass.** Two record DTOs and a Lombok entity, separate from each other, mapped by MapStruct. No `Map<String, Object>`. |
| IX. Centralised Validation and Error Handling | **Pass.** No new exception. Every error is an existing exception or framework path, handled by the single `GlobalExceptionHandler` in the shared shape. |
| X. Configuration Over Hard-Coding | **Pass.** The fixture location is configured as `jo.leavers.fixture` / `JO_LEAVERS_FIXTURE` (R4), and an empty fixture is supported. |
| XI. Testability | **Pass (planned).** Unit, controller, integration (OpenAPI contract, start-up, clock, `500`), functional (AC-001 to AC-024 and golden files) and smoke tests (R8). |
| XII. Simplicity and Maintainability | **Pass.** A linear filter over 60 sorted records, with no index or cache (R6). No schema framework (R2). |
| XIII. Automated Quality Gates | **Pass (planned).** `-Werror`, Checkstyle, JaCoCo and OWASP are unchanged, and the new code is covered to the existing gate. |
| XIV. Observability & Traceability | **Pass.** The existing correlation-ID filter covers `/api/v1/leavers`. Rejections log the interceptor's sanitised names, never values. |
| XV. Security by Design | **Pass.** The route is behind the existing bearer filter (prefix `/api/`), and authentication is checked first (FR-003, AC-018). Nothing is relaxed. |
| XVI. Object-Oriented Design Discipline | **Pass.** Small single-purpose classes. The controller talks only to the service, and the validator is separate from the loader, as for People. |
| XVII. Postman Artifacts | **Pass (planned).** A "Leavers" folder of 21 requests with tests. Every environment file gains `leaversMidDate` (R9). |
| XVIII. API Contract and Swagger/OpenAPI | **Pass (planned).** The document is generated from annotations under the "People" tag, and the shared parts come from the extended customiser. `LeaversOpenApiContractTest` checks the document against actual responses (FR-053). |

**Non-principle checks**:
- **CLAUDE.md "Source of truth" rule**: there is no constitution conflict, so no amendment is needed. The three clarifications are spec decisions you made (spec Clarifications).
- **Earlier artefacts that become stale**:
  - 013's spec: DF-11 row gets a note that leavers are closed by 017 and deleted stays open;
  - `PaginationResponse` Javadoc already names leavers, so it needs no change;
  - the README's People section and its open deferred items;
  - CLAUDE.md's "Current repo state";
  - 013's contract gets a pointer to `contracts/leavers-api.md`.

**Result**: No violations. Nothing for Complexity Tracking.

**Post-design re-check (after Phase 1)**: Still passes. The design adds no dependency, layer or exception class. The only change to 013 code is the R2 extraction, which preserves behaviour; `FixturePeopleRepositoryTest`'s pinned messages prove it. `PeopleDatasetValidator` and `FixturePeopleRepository` stay on the guard's reviewed list, and the new `FixtureShape` names no type.

## Project Structure

### Documentation (this feature)

```text
specs/017-leavers-api/
├── plan.md                 # This file
├── research.md             # Phase 0: decisions R1–R10
├── data-model.md           # Phase 1: DTOs, fixture record, generation (LG-*) and start-up (L-*) rules
├── quickstart.md           # Phase 1: run and check guide
├── contracts/
│   └── leavers-api.md      # Phase 1: HTTP contract
├── checklists/
│   └── requirements.md     # From /speckit-specify
└── tasks.md                # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
src/main/java/uk/gov/hmcts/ctam/jo/
├── config/ApiPaths.java                         # + LEAVERS = "/api/v1/leavers"
├── config/LeaversProperties.java                # NEW: jo.leavers.fixture (R4)
├── config/WebConfig.java                        # + register DeclaredQueryParametersInterceptor for LEAVERS (R1)
├── config/OpenApiConfig.java                    # isDocumentedHere also matches LEAVERS; + PEOPLE_TAG, PEOPLE_TAG_DESCRIPTION (R1, R7)
├── controllers/PeopleController.java            # @Tag uses the shared constants; document unchanged (R7)
├── controllers/LeaversController.java           # NEW: searchLeavers, "People" tag (R7)
├── domain/LeaverResponse.java                   # NEW (data-model § 1)
├── domain/LeaverApiResponse.java                # NEW
├── entity/LeaverRecord.java                     # NEW (data-model § 2)
├── mappers/LeaversMapper.java                   # NEW (MapStruct)
├── repository/LeaversRepository.java            # NEW interface: findAll() in (left_on, id) order
├── repository/FixtureLeaversRepository.java     # NEW: load, validate (needs PeopleRepository, R3), order
├── repository/LeaversDatasetValidator.java      # NEW: L-1 … L-8 (data-model § 4)
├── repository/FixtureShape.java                 # NEW: shape check and array reader moved from People (R2)
├── repository/FixtureRuleException.java         # MOVED: top level, from PeopleDatasetValidator (R2)
├── repository/PeopleDatasetValidator.java       # uses FixtureShape; messages unchanged
├── repository/FixturePeopleRepository.java      # uses FixtureShape.readArray; messages unchanged
└── services/LeaversService.java                 # NEW: parse → filter → paginate → map (R6)

src/main/resources/
├── application.yml                              # + jo.leavers block (R4)
└── people/leavers.json                          # NEW: 60 leavers (data-model § 3)

src/test/java/uk/gov/hmcts/ctam/jo/              # R8: unit and @WebMvcTest
├── controllers/LeaversControllerTest.java       # NEW
├── services/LeaversServiceTest.java             # NEW
├── mappers/LeaversMapperTest.java               # NEW
├── domain/LeaversSerialisationTest.java         # NEW: exact keys, order and types
├── repository/FixtureLeaversRepositoryTest.java # NEW: every L-rule
├── repository/LeaversFixtureRulesTest.java      # NEW: every LG-rule, incl. LG-8 against office_holders.json
├── repository/FixturePeopleRepositoryTest.java  # unchanged; must stay green (proves R2)
├── config/LeaversPropertiesTest.java            # NEW
├── config/OpenApiConfigTest.java                # + leavers path gets the shared parts
└── testsupport/LeaversFixtures.java             # NEW: builders for small test datasets
src/test/resources/leavers/                      # NEW: empty, minimal and invalid fixtures for the L-rules

src/integrationTest/java/uk/gov/hmcts/ctam/jo/
├── LeaversOpenApiContractTest.java              # NEW
├── LeaversStartupIntegrationTest.java           # NEW: duplicate, clash with People, empty
├── LeaversClockIndependenceIntegrationTest.java # NEW: SC-003
└── InternalFailureIntegrationTest.java          # + leavers route 500
src/integrationTest/resources/leavers/           # NEW: empty.json, invalid-duplicate-id.json, clash.json

src/functionalTest/java/uk/gov/hmcts/ctam/jo/
├── LeaversFunctionalTest.java                   # NEW: AC-001 … AC-024
└── testsupport/LeaversHttp.java                 # NEW
src/functionalTest/resources/golden/
├── leavers_default_page1.json                   # NEW
└── leavers_all.json                             # NEW (per_page=60)

src/smokeTest/java/uk/gov/hmcts/ctam/jo/
├── LeaversSmokeTest.java                        # NEW: SC-009
└── DeploymentSmokeTest.java                     # + leaversAreServed (FR-056)
src/testFixtures/java/uk/gov/hmcts/ctam/jo/testsupport/
├── ContractMessages.java                        # + left_since messages
└── ContractPaths.java                           # + LEAVERS

postman/ctam-jomockapi.postman_collection.json   # + "Leavers" folder (R9)
postman/ctam-jomockapi*.postman_environment.json # + leaversMidDate in all four environments
README.md, CLAUDE.md                             # FR-055
specs/013-people-api/spec.md                     # DF-11 note: leavers closed by 017, deleted open
specs/013-people-api/contracts/people-api.md     # pointer to 017's contract
```

**Structure Decision**: The existing single Spring Boot project and layer-by-layer packages (Principle II). Leavers code sits beside the People code in the same layer packages. The chart, the Jenkinsfiles and the Dockerfile are unchanged: the route needs no new configuration in any deployed environment, because the fixture is on the classpath.

## Implementation order (for `/speckit-tasks`)

1. **Baseline:** run `./gradlew check -PskipOwasp` before any change, and record the counts.
2. **Refactor, test-first** (R2): extract `FixtureRuleException` and `FixtureShape`. `FixturePeopleRepositoryTest` and every other test must stay green with no edits, which proves People's behaviour is unchanged.
3. **Data:**
   - `LeaversProperties` and the `jo.leavers` block;
   - `LeaverRecord`;
   - generate `leavers.json` with the throwaway script;
   - `LeaversFixtureRulesTest`, including LG-8;
   - pick `leaversMidDate` from the generated data.
4. **Loading, test-first:**
   - `LeaversDatasetValidator` and `FixtureLeaversRepository`, with the L-rules and their invalid fixtures;
   - the clash check against `PeopleRepository`.
5. **Serving:**
   - `LeaverResponse`, `LeaverApiResponse`, `LeaversMapper`, `LeaversService` and `LeaversController`;
   - the `ApiPaths`, `WebConfig` and `OpenApiConfig` wiring;
   - unit and controller tests.
6. **Suites:**
   - integration: contract, start-up, clock and `500`;
   - functional, with golden files;
   - smoke: latency, plus the deployment check.
7. **Artefacts:**
   - Postman folder and the four environments;
   - README and CLAUDE.md;
   - the DF-11 note in 013's spec, and the pointer in 013's contract.
8. **Final gates:**
   - `check -PskipOwasp`;
   - `smokeTest -Dperf.strict=true`;
   - newman against `bootRun`;
   - the quickstart walk-through.

## Complexity Tracking

No violations to justify.

## Implementation notes

- **Baseline (T001, 2026-12-18, before any change)**: `./gradlew check -PskipOwasp` green. Tests: `test` 891, `integrationTest` 159, `functionalTest` 742, `smokeTest` 23, all passing. JaCoCo: lines 1,341/1,364 (98.31%), branches 496/529 (93.76%).
- **Refactor (T002–T004)**: `FixtureRuleException` and `FixtureShape` moved out of the People loader. `test` and `integrationTest` pass with no test edited, including `FixturePeopleRepositoryTest`, `PeopleStartupIntegrationTest` and `NoTypeSpecificCodeTest`. The guard caught two words in the new files' comments on the first run ("appointments" in an example and "location" in "the fixture's location"); both were reworded.
- **Fixture (T010)**: generated once by a throwaway Python script kept outside the repository, seed `17017`. It holds 60 leavers in `per_id` order (800001–800060; `personal_code` 8100001 upward in steps of 7). `left_on` covers 2019–2025 (7 years) and all 12 months (five leavers per month). Two dates are shared: 2020-01-19 and 2024-06-22 (the second set deliberately, on leavers 6 and 38). 20 leavers (every third) have `last_updated` equal to `left_on`; the other 40 are 1 to 180 days later, the latest 2026-05-22. **`leaversMidDate` = `2022-09-08`**: 30 leavers left on or after it and 30 before.
- **No-regression check (T036)**: `git diff --stat master -- src/functionalTest/resources/golden/ src/functionalTest/java/` shows only new leavers files plus one additive helper, `ReferenceDataHttp.getWithHeader` (+10 lines; no existing method changed). No earlier golden file changed, and `NoTypeSpecificCodeTest` wasn't edited.
- **Quality gates (T045, 2026-12-18)**: `./gradlew check -PskipOwasp` green. Tests: `test` 995 (+104), `integrationTest` 171 (+12), `functionalTest` 802 (+60), `smokeTest` 26 (+3), all passing, none skipped. JaCoCo: lines 1,450/1,476 (98.24%), branches 532/569 (93.50%), above the 90%/80% gate. The first run failed Checkstyle on four lines over 120 characters (three test files and `DeploymentSmokeTest`'s Javadoc); they were wrapped. `./gradlew smokeTest -Dperf.strict=true` green: p95 over 20 measured calls was 1 ms for both `?left_since=2000-01-01` and `?left_since=2000-01-01&per_page=60` (strict target 100 ms).
- **Postman (T046)**: newman against `./gradlew bootRun` with the local environment: 163 requests (21 in "Leavers"), 662 assertions, 0 failures. The app was stopped afterwards.
- **Quickstart (T047)**: §§ 3–5 walked through against a running copy (`bootRun`, which `./start.sh` wraps). All 17 manual checks gave the expected results, and Swagger's "People" tag lists `searchPeople`, `getPerson` and `searchLeavers`. One mismatch, in the document: check 2's jq expression `.results | length, .pagination.more_pages` binds as `.results | (length, .pagination.more_pages)` and fails on the second half, so it now reads `(.results | length), .pagination.more_pages`. § 5: an empty fixture starts and serves `"results": []` with `pages` 0. A duplicated `id` stops start-up with `Invalid leavers fixture file:…: duplicate id (leaver <id>)`. A `per_id` of 900001 stops it with `… per_id 900001 is also an office holder's (leaver <id>)`. The app was stopped after each run.
