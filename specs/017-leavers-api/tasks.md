---

description: "Task list for 017-leavers-api"
---

# Tasks: Leavers API

**Input**: Design documents from `/specs/017-leavers-api/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/leavers-api.md](./contracts/leavers-api.md), [quickstart.md](./quickstart.md)

**Tests**: Required. The spec (SC-001, FR-035, FR-053) and the constitution (Principle XI) require unit, integration (including OpenAPI contract), functional and smoke coverage. New components are built test-first: unit tests are written and seen to fail before the main code.

**Organization**: Tasks are grouped by the spec's user stories, US1–US8, so each can be verified independently. Story phases run in priority order:
- **P1:** US1, US2, US3 and US5
- **P2:** US4, US6 and US7
- **P3:** US8

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story this task belongs to (US1–US8)
- Every task names exact file paths

## Path Conventions

This is a single Gradle project at the repository root. The base package is `uk.gov.hmcts.ctam.jo`, written below as `…/jo/`.
- **Main code:** `src/main/java/…/jo/` and `src/main/resources/`.
- **Test suites:** `src/test/java/…/jo/` (unit), `src/integrationTest/java/…/jo/`, `src/functionalTest/java/…/jo/` and `src/smokeTest/java/…/jo/`.
- **Unit-test leavers fixtures:** `src/test/resources/leavers/` (valid) and `src/test/resources/leavers/invalid/`.
- **Shared test helpers:** `src/testFixtures/java/…/jo/testsupport/`.

Rule references:
- **LG-n and L-n** are the generation and start-up rules in [data-model.md § 3–4](./data-model.md).
- **Rn** are the decisions in [research.md](./research.md).
- **Error messages** are the constants in `ContractMessages`, from the contract's error table.
- **Postman** uses only `{{baseUrl}}`, `{{bearerToken}}`, `{{invalidBearerToken}}` and the new `{{leaversMidDate}}`.

**Guard rule for every new main file:** no reference-data type name in any spelling, including comments (FR-051, R10). Leavers files are **not** added to `PEOPLE_SOURCES`.

---

## Phase 1: Setup

**Purpose**: Start from a known-green baseline.

- [X] T001 Run `./gradlew check -PskipOwasp` on the branch before any change. Record the per-suite test counts and the overall JaCoCo line and branch coverage (from build/reports/jacoco/test/jacocoTestReport.xml) under a new `## Implementation notes` heading at the end of specs/017-leavers-api/plan.md

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**:
- The behaviour-preserving refactor (R2), so the leavers loader can share People's shape checks.
- The configuration, records, fixture, repository and route wiring that every story needs.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

### Refactor (R2): People's behaviour must not change

- [X] T002 Move `FixtureRuleException` from a nested class of `PeopleDatasetValidator` to a top-level package-private class in src/main/java/…/jo/repository/FixtureRuleException.java, and update the references in src/main/java/…/jo/repository/PeopleDatasetValidator.java and src/main/java/…/jo/repository/FixturePeopleRepository.java
- [X] T003 Extract the key-shape check (`Kind`, `Key`, `keys(…)`, `checkKeys(…)`, `hasKind(…)`) from `PeopleDatasetValidator` and `readArray` from `FixturePeopleRepository` into a new package-private src/main/java/…/jo/repository/FixtureShape.java:
  - `checkKeys` takes a `Function<String, FixtureRuleException>` that adds the owner suffix;
  - `readArray(fixture, resourceLoader, mapper, String holds)` builds "must be a JSON array of <holds>".

  `PeopleDatasetValidator` and `FixturePeopleRepository` call it with "(office holder <id>)" and "office holders", so every message stays byte-for-byte the same. Keep the class free of type names (R10).
- [X] T004 Run `./gradlew test integrationTest -PskipOwasp` with no test edited, and confirm src/test/java/…/jo/repository/FixturePeopleRepositoryTest.java, src/integrationTest/java/…/jo/PeopleStartupIntegrationTest.java and src/test/java/…/jo/architecture/NoTypeSpecificCodeTest.java pass unchanged (proves R2)

### Shared test constants

- [X] T005 [P] Add `LEAVERS = "/api/v1/leavers"` to src/testFixtures/java/…/jo/testsupport/ContractPaths.java, and add `LEFT_SINCE_REQUIRED = "left_since is required."` and `LEFT_SINCE_INVALID = "left_since must be a valid date."` to src/testFixtures/java/…/jo/testsupport/ContractMessages.java, citing contracts/leavers-api.md § Errors

### Configuration and records

- [X] T006 [P] Write src/test/java/…/jo/config/LeaversPropertiesTest.java first, modelled on PeoplePropertiesTest. It covers: binds `jo.leavers.fixture`; blank or missing fails validation; the default is `classpath:people/leavers.json`.
- [X] T007 Create src/main/java/…/jo/config/LeaversProperties.java (validated record, `@ConfigurationProperties("jo.leavers")`, `@NotBlank String fixture`). No registration is needed: `Application`'s `@ConfigurationPropertiesScan` picks up every record in `config/`. Add the `jo.leavers.fixture: ${JO_LEAVERS_FIXTURE:classpath:people/leavers.json}` block, with its comment, to src/main/resources/application.yml (R4).
- [X] T008 [P] Create src/main/java/…/jo/entity/LeaverRecord.java: Lombok `@Value @Builder @Jacksonized`, boxed fields `id`, `perId`, `personalCode`, `leaver`, `leftOn`, `lastUpdated` with `@JsonProperty` snake_case names (data-model § 2).
- [X] T009 [P] Create src/main/java/…/jo/domain/LeaverResponse.java and src/main/java/…/jo/domain/LeaverApiResponse.java as records with `@JsonProperty`, `@JsonPropertyOrder` in the order of data-model § 1, and `@Schema` (all required; `uuid`, `int64` and `date` formats; examples; description "One page of the leavers who left on or after left_since.") (R7).

### Fixture

- [X] T010 Generate src/main/resources/people/leavers.json once, with a throwaway script kept outside the repository (fixed seed), meeting LG-1 to LG-9 (R5).
  - Record the seed, the language, the count of leavers whose `last_updated` equals `left_on`, the shared `left_on` dates and the distinct years and months under Implementation notes in specs/017-leavers-api/plan.md.
  - Choose `leaversMidDate`, a `left_on` in the middle of the dataset that splits it into two non-empty parts. Record it and the number of leavers on or after it.
- [X] T011 Write src/test/java/…/jo/repository/LeaversFixtureRulesTest.java with one test per LG rule (LG-1 to LG-9):
  - LG-5 reads `jo.people.reference-date` from src/main/resources/application.yml;
  - LG-8 reads src/main/resources/people/office_holders.json and asserts no shared `id`, `per_id` or `personal_code`;
  - LG-9 fails on any `\u` escape.

  Run it green against T010's fixture.

### Loading (basic)

- [X] T012 Create src/main/java/…/jo/repository/LeaversRepository.java (`List<LeaverRecord> findAll()`, documented as ordered by `left_on`, then `id`) and a first src/main/java/…/jo/repository/FixtureLeaversRepository.java with:
  - a constructor taking `LeaversProperties`, `PeopleRepository`, `ResourceLoader` and `JsonMapper`;
  - L-1 via `FixtureShape.readArray(…, "leavers")`;
  - L-2 and L-3 via `FixtureShape.checkKeys` with the "(leaver <id>)" or "(record at position <n>)" suffix;
  - binding with `StrictFixtureJson`;
  - sorting by (`left_on`, `id`);
  - failures wrapped as `IllegalStateException("Invalid leavers fixture <location>: …")`.

  Put the L-rules in a new src/main/java/…/jo/repository/LeaversDatasetValidator.java. US3 adds L-8 and US6 adds L-4 to L-7.
- [X] T013 Write src/test/java/…/jo/repository/FixtureLeaversRepositoryTest.java for L-1 to L-3, the order and the empty fixture, with fixtures in src/test/resources/leavers/:
  - `minimal.json` (three leavers, out of order, two sharing a `left_on`);
  - `empty.json`;
  - `invalid/not-json.json`, `invalid/not-an-array.json`, `invalid/record-not-an-object.json`, `invalid/missing-id.json`, `invalid/upper-case-id.json`, `invalid/missing-key.json`, `invalid/null-required.json`, `invalid/unknown-key.json`, `invalid/string-per-id.json`, `invalid/string-boolean.json` and `invalid/impossible-date.json`.

  Each invalid case is a table row of file and expected message.

  Add src/test/java/…/jo/testsupport/LeaversFixtures.java, modelled on `PeopleFixtures`:
  - `properties(fixture)`;
  - `repository(leaversFixture)`, against an empty People dataset;
  - `repository(leaversFixture, peopleFixture)`, against `PeopleFixtures.repository(peopleFixture)`.

### Route wiring

- [X] T014 Add `LEAVERS = "/api/v1/leavers"` to src/main/java/…/jo/config/ApiPaths.java. Register `DeclaredQueryParametersInterceptor` for `ApiPaths.LEAVERS` in src/main/java/…/jo/config/WebConfig.java. Add `path.equals(ApiPaths.LEAVERS)` to `isDocumentedHere` in src/main/java/…/jo/config/OpenApiConfig.java, and update its Javadoc to name leavers (R1). In the same file add `PEOPLE_TAG = "People"` and `PEOPLE_TAG_DESCRIPTION = "Synthetic judicial office holders."`, and switch the `@Tag` in src/main/java/…/jo/controllers/PeopleController.java to them, so both controllers share one tag definition (R7). The generated document doesn't change: `PeopleOpenApiContractTest` must pass unedited.

**Checkpoint**: `./gradlew check -PskipOwasp` is green. The leavers fixture loads at start-up and nothing is served yet.

---

## Phase 3: User Story 1 - Integrator Finds People Who Have Left Since a Date (Priority: P1) 🎯 MVP

**Goal**: `GET /api/v1/leavers?left_since=…` returns the leavers who left on or after the date, ordered by `left_on` then `id`, as `{results, pagination}`.

**Independent Test**: `left_since=2000-01-01` returns 60 results across pages. `left_since={{leaversMidDate}}` returns exactly those on or after it. `left_since=2999-01-01` returns none. Repeated requests are identical.

### Tests for User Story 1 (write first; see them fail)

- [X] T015 [P] [US1] Write src/test/java/…/jo/services/LeaversServiceTest.java (Mockito: repository, a real `QueryParameterParser`, `Paginator` and mapper). It covers:
  - inclusive filter (a leaver on `left_since` is included, EC-001);
  - order kept;
  - no match → empty results with `pages` 0;
  - `last_updated` ignored by the filter (EC-007);
  - parameters checked in the order `left_since`, `page`, `per_page` (EC-009).
- [X] T016 [P] [US1] Write src/test/java/…/jo/mappers/LeaversMapperTest.java (every field copied) and src/test/java/…/jo/domain/LeaversSerialisationTest.java:
  - exact keys in data-model § 1 order;
  - `leaver` a JSON boolean;
  - dates as `YYYY-MM-DD`;
  - `per_id` a JSON integer;
  - no null field.
- [X] T017 [P] [US1] Write src/test/java/…/jo/controllers/LeaversControllerTest.java (`@WebMvcTest`). It covers: `200`, `application/json`, body passed through from the service, and every parameter bound as a raw string and handed over unchanged.

### Implementation for User Story 1

- [X] T018 [US1] Create src/main/java/…/jo/mappers/LeaversMapper.java (MapStruct, `componentModel = "spring"`, `unmappedTargetPolicy = ERROR`, `LeaverRecord` → `LeaverResponse`).
- [X] T019 [US1] Create src/main/java/…/jo/services/LeaversService.java with:
  - constants `LEFT_SINCE`, `PAGE` and `PER_PAGE`;
  - `search(leftSince, page, perPage)`: parse with `QueryParameterParser`, filter `!leftOn.isBefore(since)`, `Paginator.paginate`, map (R6).
- [X] T020 [US1] Create src/main/java/…/jo/controllers/LeaversController.java with:
  - `@RequestMapping(ApiPaths.LEAVERS)`, `@Tag(name = OpenApiConfig.PEOPLE_TAG, description = OpenApiConfig.PEOPLE_TAG_DESCRIPTION)` (T014; never a copied string), and `@SecurityRequirement`;
  - `searchLeavers` as `@GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)`, as for People, so an unacceptable `Accept` header gives `406` before any parameter is checked (EC-009), with the three `@RequestParam(required = false) String` parameters, documented per contracts/leavers-api.md;
  - a `400` example using `OpenApiConfig.ERROR_EXAMPLE_START`/`END` (R7);
  - no People-only parameter named in main code, comments included: `include_previous_appointments` contains the guarded fragment "appointment", and leavers files are not in `PEOPLE_SOURCES`. Write "People-only parameters" instead. Tests may name it, because the guard only scans main code.

  Make T015–T017 pass.
- [X] T021 [US1] Write src/functionalTest/java/…/jo/testsupport/LeaversHttp.java (field list, ids in order, GET helpers using `TestTarget`). Write the US1 scenarios AC-001 to AC-005 in src/functionalTest/java/…/jo/LeaversFunctionalTest.java, and the golden file src/functionalTest/resources/golden/leavers_default_page1.json. The tests include:
  - a repeat check: the same request sent 100 times in a row gives 100 identical bodies (SC-003), as `PeopleFunctionalTest` does;
  - the restart evidence for AC-004 and SC-003: every test run starts a new JVM and compares against the fixed golden file, as in 013 (say so in the test's Javadoc);
  - on a `200` response, the `X-Correlation-Id` sent is echoed, and one is generated when none is sent (FR-004).
- [X] T022 [P] [US1] Write src/integrationTest/java/…/jo/LeaversClockIndependenceIntegrationTest.java, following PeopleClockIndependenceIntegrationTest: identical responses with the clock set years apart (AC-004, SC-003).

**Checkpoint**: US1 works on its own. `./gradlew check -PskipOwasp` is green.

---

## Phase 4: User Story 2 - Integrator Pages Through Leavers (Priority: P1)

**Goal**: `page` and `per_page` page the results with 013's rules and pagination block.

**Independent Test**: Walk every page at sizes 1, 7, 50 and 60: each leaver appears once, in order, and the block is right on every page.

- [X] T023 [P] [US2] Add paging cases to src/test/java/…/jo/services/LeaversServiceTest.java: defaults 1 and 50; past the last page; `per_page` above the match count; leading zeros (EC-004); `page` and `per_page` at 9223372036854775807 (EC-003).
- [X] T024 [US2] Add AC-006 to AC-009 and SC-002 to src/functionalTest/java/…/jo/LeaversFunctionalTest.java: a parameterised walk over sizes 1, 7, 50 and 60, with the union equal to the whole ordered dataset. Add the golden file src/functionalTest/resources/golden/leavers_all.json (`per_page=60`).

**Checkpoint**: US1 and US2 pass together.

---

## Phase 5: User Story 3 - Leavers Agree With the Current Office Holders (Priority: P1)

**Goal**: No leaver is an office holder or shares an identifier with one, checked at start-up (L-8) and by the build (LG-8).

**Independent Test**: The configured People data and the leavers share no `id`, `per_id` or `personal_code`, and a leaver's `id` gets `404` on the People route.

- [X] T025 [P] [US3] Add L-8 cases to src/test/java/…/jo/repository/FixtureLeaversRepositoryTest.java first: `LeaversFixtures.repository(…, PeopleFixtures.MINIMAL)` (a small People fixture), with leavers fixtures src/test/resources/leavers/invalid/clash-id.json, clash-per-id.json and clash-personal-code.json. Expected messages follow "<field> <value> is also an office holder's (leaver <id>)". Add a case where an empty People dataset accepts any leaver.
- [X] T026 [US3] Implement L-8 in src/main/java/…/jo/repository/LeaversDatasetValidator.java. Build the three identifier sets from `PeopleRepository.findAll()` in `FixtureLeaversRepository`'s constructor, and check each leaver against them after its own rules (R3). Make T025 pass.
- [X] T027 [US3] Add AC-010 and AC-011 to src/functionalTest/java/…/jo/LeaversFunctionalTest.java: no shared identifiers between a full leavers search and a full People search; `GET /api/v1/people/{leaver id}` → `404`.
- [X] T028 [P] [US3] Add a clash case to src/integrationTest/java/…/jo/LeaversStartupIntegrationTest.java (new). The context fails to start with `jo.leavers.fixture=classpath:leavers/clash.json`, a leaver whose `per_id` is 900001, and the cause message names the rule and the leaver. Put the fixture in src/integrationTest/resources/leavers/clash.json.

**Checkpoint**: US1–US3 pass, and SC-004 holds.

---

## Phase 6: User Story 5 - Requests Without Valid Credentials Are Refused (Priority: P1)

**Goal**: The route returns `401` without a valid token, and authentication is checked first.

**Independent Test**: Call with no token and with a wrong token, each also with an otherwise invalid request.

- [X] T029 [US5] Add AC-017 and AC-018 to src/functionalTest/java/…/jo/LeaversFunctionalTest.java:
  - no header and an invalid token each give `401`, the fixed message, `WWW-Authenticate: Bearer` and no `results`;
  - an invalid token with a missing `left_since` still gives `401`;
  - an invalid token with `foo=1` still gives `401`.

**Checkpoint**: Every P1 story passes.

---

## Phase 7: User Story 4 - Invalid Requests Are Rejected (Priority: P2)

**Goal**: Every invalid request in the Error Scenario Summary returns its status and fixed message.

**Independent Test**: Send each row of the Error Scenario Summary.

- [X] T030 [P] [US4] Add rejection cases to src/test/java/…/jo/controllers/LeaversControllerTest.java:
  - `left_since` missing, empty, `yesterday`, `2025-06-01T00:00:00Z` and `2025-02-30`;
  - `page=0`, `page=-1`, `page=1.5`, `page=abc`, an empty `page` and `page=9223372036854775808`;
  - the same values for `per_page`;
  - `foo=1`, `updated_since=2000-01-01` and `include_previous_appointments=true` (EC-008);
  - a repeated `page`.

  Each case checks the `400` and the message from `ContractMessages`.
- [X] T031 [US4] Add AC-012 to AC-016 to src/functionalTest/java/…/jo/LeaversFunctionalTest.java over real HTTP:
  - the T030 classes;
  - `/api/v1/leavers/` and `/api/v1/leavers/x` → `404` "Resource not found.";
  - `POST` → `405`;
  - `Accept: text/plain` → `406`, including with no `left_since`, which still gives `406`, not `400` (EC-009);
  - `X-Correlation-Id` echoed and equal to `traceId` on errors (FR-004).

**Checkpoint**: SC-006 holds.

---

## Phase 8: User Story 6 - The Service Refuses a Broken Leavers Dataset (Priority: P2)

**Goal**: Rules L-4 to L-7 are enforced at start-up, naming the rule and the record. An empty fixture is valid.

**Independent Test**: Start against fixtures that each break one rule, and against `[]`.

- [X] T032 [P] [US6] Add L-4 to L-7 cases to src/test/java/…/jo/repository/FixtureLeaversRepositoryTest.java first, with fixtures in src/test/resources/leavers/invalid/: per-id-zero.json, personal-code-letters.json, duplicate-id.json, duplicate-per-id.json, duplicate-personal-code.json, leaver-false.json, last-updated-before-left-on.json and two-broken.json (the first failure is reported, deterministically).
- [X] T033 [US6] Implement L-4 to L-7 in src/main/java/…/jo/repository/LeaversDatasetValidator.java, in data-model § 4 order. Insert them **before** US3's L-8 check, so each record runs L-1 to L-8 in table order and `two-broken.json` reports the same first failure on every start. Make T032 pass, and keep T025's L-8 cases green.
- [X] T034 [US6] Complete src/integrationTest/java/…/jo/LeaversStartupIntegrationTest.java:
  - `classpath:leavers/invalid-duplicate-id.json` refuses to start with `Invalid leavers fixture …: duplicate id (leaver <id>)`;
  - `classpath:leavers/empty.json` starts, and a search returns `200`, `"results": []` and `pages` `0` (AC-019, AC-020, EC-006).

  Put both fixtures in src/integrationTest/resources/leavers/.

**Checkpoint**: Every start-up rule is enforced and tested.

---

## Phase 9: User Story 7 - Existing Behaviour Is Unchanged (Priority: P2)

**Goal**: Every earlier response, golden file and guard is unchanged.

**Independent Test**: The earlier suites and golden files are untouched and green.

- [X] T035 [P] [US7] Add a leavers case to src/integrationTest/java/…/jo/InternalFailureIntegrationTest.java. `LeaversRepository.findAll()` throwing gives `500` "Internal server error." with the correlation ID and no internal detail (EC-010).
- [X] T036 [US7] Confirm `git diff --stat master -- src/functionalTest/resources/golden/ src/functionalTest/java/` lists only the new leavers files, and that `NoTypeSpecificCodeTest` (including `listedPeopleSourcesAreExactlyThePlannedOnes`) passes unedited (AC-021, AC-022, SC-008). Record the result under Implementation notes in specs/017-leavers-api/plan.md.

**Checkpoint**: Every P2 story passes.

---

## Phase 10: User Story 8 - Documentation and Example Requests Cover the New Route (Priority: P3)

**Goal**: The route is fully described in OpenAPI and exercised by a Postman folder.

**Independent Test**: Fetch `/v3/api-docs`, and run newman against a running instance.

- [X] T037 [P] [US8] Add leavers assertions to src/test/java/…/jo/config/OpenApiConfigTest.java: the shared `401`, `406` and `500` and the correlation header are added to `/api/v1/leavers`, and a path such as `/api/v1/leavers_archive` would not match.
- [X] T038 [US8] Write src/integrationTest/java/…/jo/LeaversOpenApiContractTest.java, modelled on PeopleOpenApiContractTest. It checks:
  - path, `operationId` `searchLeavers` and tag "People";
  - the three parameters with type, format, required, minimum and default;
  - `200` → `LeaverApiResponse` with `LeaverResponse` (six required properties, formats) and `PaginationResponse`;
  - `400`, `401`, `406` and `500`;
  - a real response validates against the document (FR-053, AC-023).
- [X] T039 [US8] Add a "Leavers" folder after "People" in postman/ctam-jomockapi.postman_collection.json, with the requests of research R9. Each has tests for status, structure and key values, and uses only environment variables for environment values. Insert it as text, so existing requests' formatting is untouched.
- [X] T040 [P] [US8] Add `leaversMidDate` (the value from T010) to postman/ctam-jomockapi.postman_environment.json, postman/ctam-jomockapi.preview.postman_environment.json, postman/ctam-jomockapi.aat.postman_environment.json and postman/ctam-jomockapi.prod.postman_environment.json. Keep `bearerToken` empty where it is empty now.

**Checkpoint**: Every story passes.

---

## Phase 11: Polish & Cross-Cutting Concerns

- [X] T041 [P] Write src/smokeTest/java/…/jo/LeaversSmokeTest.java, modelled on PeopleSmokeTest: p95 for a default search and for `per_page=60`, every call `200`, with 002's bounds (SC-009). Add `leaversAreServed` to src/smokeTest/java/…/jo/DeploymentSmokeTest.java: a token-authenticated search returns `200` with `results` and `pagination` (FR-056).
- [X] T042 [P] Update README.md: the leavers route, its parameters and errors, the dataset and its rules (LG and L), `JO_LEAVERS_FIXTURE`, D-10, DF-11 closed for leavers and open for deleted, and the Postman `leaversMidDate` variable (FR-055).
- [X] T043 [P] Add a `017-leavers-api` entry to "Current repo state" in CLAUDE.md, in the style of the 013 entry: route, fixture, start-up rules, clash check, the R2 refactor, tests, D-10 and DF-11.
- [X] T044 [P] Add a note to the DF-11 row in specs/013-people-api/spec.md: leavers closed by 017, deleted still open. Add a one-line pointer to specs/017-leavers-api/contracts/leavers-api.md in specs/013-people-api/contracts/people-api.md.
- [X] T045 Run `./gradlew check -PskipOwasp` and `./gradlew smokeTest -Dperf.strict=true`. Record the per-suite counts, JaCoCo line and branch coverage and the strict p95 values under Implementation notes in specs/017-leavers-api/plan.md.
- [X] T046 Run newman against `./gradlew bootRun`, using postman/ctam-jomockapi.postman_collection.json with postman/ctam-jomockapi.postman_environment.json, and record the request, assertion and failure counts under Implementation notes. Stop the app afterwards.
- [X] T047 Walk through specs/017-leavers-api/quickstart.md §§ 3–5 against `./start.sh`, fix any mismatch in the document or the code, and record the outcome under Implementation notes. Stop the app afterwards.

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (T001)**: none.
- **Foundational (T002–T014)**: after Setup. T002 → T003 → T004 (refactor, in order). T005, T006, T008 and T009 can run in parallel. T007 comes after T006. T010 → T011. T012 needs T003, T007, T008 and T010. T013 follows T012. T014 is independent of T010–T013. **Blocks every story.**
- **US1 (T015–T022)**: after Foundational. Tests T015–T017 come first, then T018 → T019 → T020, then T021 and T022.
- **US2 (T023–T024)**: after US1 (it needs the service and the functional class).
- **US3 (T025–T028)**: after Foundational. T027 needs US1's route.
- **US5 (T029)**: after US1.
- **US4 (T030–T031)**: after US1.
- **US6 (T032–T034)**: after Foundational. T034's empty-fixture search needs US1's route.
- **US7 (T035–T036)**: after US1.
- **US8 (T037–T040)**: after US1. T040 needs T010's `leaversMidDate`.
- **Polish (T041–T047)**: after every story. T045–T047 come last, in order.

### Story completion order

```text
Setup → Foundational → US1 (MVP) → { US2, US3, US5 } → { US4, US6, US7 } → US8 → Polish
```

US3 and US6 touch `LeaversDatasetValidator` and `FixtureLeaversRepositoryTest`, so do them one after the other, not in parallel. The functional stories (US2, US3, US4, US5) all edit `LeaversFunctionalTest`, so they also go one at a time.

### Parallel opportunities

- **Foundational:** T005, T006, T008 and T009 touch different files and can run together.
- **US1:** T015, T016 and T017 (three test classes) can run together, and so can T022 alongside T021.
- **Across stories:** T028 (integration), T035 (integration) and T037 (unit) touch different files from the functional tasks.
- **Polish:** T041, T042, T043 and T044 can run together.

## Parallel Example: User Story 1

```text
Task: "T015 [US1] LeaversServiceTest in src/test/java/…/jo/services/LeaversServiceTest.java"
Task: "T016 [US1] LeaversMapperTest and LeaversSerialisationTest"
Task: "T017 [US1] LeaversControllerTest in src/test/java/…/jo/controllers/LeaversControllerTest.java"
```

## Implementation Strategy

### MVP first (User Story 1)

1. Setup and Foundational. The refactor is proven green before anything new lands.
2. US1: the route serves filtered, ordered leavers.
3. **Stop and check**: `./gradlew check -PskipOwasp`, plus quickstart § 3 rows 1, 5 and 6.

### Incremental delivery

1. **US2:** paging, and with it SC-002.
2. **US3:** coherence with the People data, enforced at start-up (Clarifications Q1 and Q2).
3. **US5, US4, US6 and US7:** security, rejections, start-up rules and regression.
4. **US8 and Polish:** documentation, Postman, smoke tests and the final gates.

### Notes

- Run `./gradlew check -PskipOwasp` at every checkpoint, and keep it green.
- Commit or push only when the user asks.
- Don't hard-code a token. Request-sending test code uses `TestTarget` and `TestTokens`.
