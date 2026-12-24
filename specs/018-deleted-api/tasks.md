---

description: "Task list for 018-deleted-api"
---

# Tasks: Deleted API

**Input**: Design documents from `/specs/018-deleted-api/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/deleted-api.md](./contracts/deleted-api.md), [quickstart.md](./quickstart.md)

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
- **Unit-test deleted fixtures:** `src/test/resources/deleted/` (valid) and `src/test/resources/deleted/invalid/`.
- **Shared test helpers:** `src/testFixtures/java/…/jo/testsupport/`.

Rule references:
- **DG-n and D-n** are the generation and start-up rules in [data-model.md § 3–4](./data-model.md).
- **Rn** are the decisions in [research.md](./research.md).
- **Error messages** are the constants in `ContractMessages`, from the contract's error table.
- **Postman** uses only `{{baseUrl}}`, `{{bearerToken}}`, `{{invalidBearerToken}}` and the new `{{deletedMidDate}}`.

**Guard rule for every new main file:** no reference-data type name in any spelling, including comments (FR-051, R10). Write "the fixture's resource name", never "location"; write "People-only parameters", never `include_previous_appointments`. Deleted-route files are **not** added to `PEOPLE_SOURCES`.

**Identity rule:** a deleted record has no `id`. `personal_code`, compared as exact text, is its identity everywhere (R2; spec Clarifications Q2).

---

## Phase 1: Setup

**Purpose**: Start from a known-green baseline.

- [X] T001 Run `./gradlew check -PskipOwasp` on the branch before any change. Record the per-suite test counts and the overall JaCoCo line and branch coverage (from build/reports/jacoco/test/jacocoTestReport.xml) under a new `## Implementation notes` heading at the end of specs/018-deleted-api/plan.md

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The configuration, records, fixture, repository and route wiring that every story needs. No existing class is refactored (plan Scale/Scope).

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

### Shared test constants

- [X] T002 [P] Add `DELETED = "/api/v1/deleted"` to src/testFixtures/java/…/jo/testsupport/ContractPaths.java, and add `DELETED_SINCE_REQUIRED = "deleted_since is required."` and `DELETED_SINCE_INVALID = "deleted_since must be a valid date."` to src/testFixtures/java/…/jo/testsupport/ContractMessages.java, citing contracts/deleted-api.md § Errors

### Configuration and records

- [X] T003 [P] Write src/test/java/…/jo/config/DeletedPropertiesTest.java first, modelled on LeaversPropertiesTest. It covers: binds `jo.deleted.fixture`; blank or missing fails validation; the default is `classpath:people/deleted.json`.
- [X] T004 Create src/main/java/…/jo/config/DeletedProperties.java (validated record, `@ConfigurationProperties("jo.deleted")`, `@NotBlank String fixture`; `@ConfigurationPropertiesScan` registers it). Add the `jo.deleted.fixture: ${JO_DELETED_FIXTURE:classpath:people/deleted.json}` block, with its comment, after `jo.leavers` in src/main/resources/application.yml (R4). Make T003 pass.
- [X] T005 [P] Create src/main/java/…/jo/entity/DeletedRecord.java: Lombok `@Value @Builder @Jacksonized`, `@JsonIgnoreProperties(ignoreUnknown = false)`, boxed fields `personalCode`, `deleted`, `deletedOn`, `lastUpdated` with `@JsonProperty` snake_case names (data-model § 2), modelled on LeaverRecord.
- [X] T006 [P] Create src/main/java/…/jo/domain/DeletedResponse.java and src/main/java/…/jo/domain/DeletedApiResponse.java as records with `@JsonProperty`, `@JsonPropertyOrder` in the order of data-model § 1, and `@Schema` (all required; `date` formats; examples; `DeletedApiResponse` description "One page of the records deleted on or after deleted_since.") (R7), modelled on LeaverResponse and LeaverApiResponse.

### Fixture

- [X] T007 Generate src/main/resources/people/deleted.json once, with a throwaway script kept outside the repository (fixed seed), meeting DG-1 to DG-9 (R5): 40 records, `personal_code` 7100001 upward in steps of 7, written in `personal_code` order.
  - Record the seed, the language, the count of records whose `last_updated` equals `deleted_on`, the shared `deleted_on` dates and the distinct years and months under Implementation notes in specs/018-deleted-api/plan.md.
  - Generate the data so that the 20th and 21st records in served order have different `deleted_on` dates. Choose `deletedMidDate` as the 21st record's `deleted_on`, so 20 records fall on or after it and 20 before. Record it.
- [X] T008 Write src/test/java/…/jo/repository/DeletedFixtureRulesTest.java with one test per DG rule (DG-1 to DG-9), modelled on LeaversFixtureRulesTest:
  - DG-4 reads `jo.people.reference-date` from src/main/resources/application.yml;
  - DG-7 reads src/main/resources/people/office_holders.json and src/main/resources/people/leavers.json and asserts no shared `personal_code` (exact text);
  - DG-8 fails on any `\u` escape;
  - DG-9 checks the file order is ascending `personal_code`.

  Run it green against T007's fixture.

### Loading (basic)

- [X] T009 Create src/main/java/…/jo/repository/DeletedRepository.java (`List<DeletedRecord> findAll()`, documented as ordered by `deleted_on`, then `personal_code` as text) and a first src/main/java/…/jo/repository/FixtureDeletedRepository.java with:
  - a constructor taking `DeletedProperties`, `PeopleRepository`, `LeaversRepository`, `ResourceLoader` and `JsonMapper` (R3);
  - D-1 via `FixtureShape.readArray(…, "deleted records")`;
  - D-2 and D-3 via `FixtureShape.checkKeys` with the "(deleted record <personal_code>)" or "(record at position <n>)" suffix;
  - binding with `StrictFixtureJson`;
  - sorting by (`deleted_on`, `personal_code`) with `String.compareTo`;
  - failures wrapped as `IllegalStateException("Invalid deleted fixture <resource>: …")`.

  Put the D-rules in a new src/main/java/…/jo/repository/DeletedDatasetValidator.java. US3 adds D-7 and US6 adds D-4 to D-6.
- [X] T010 Write src/test/java/…/jo/repository/FixtureDeletedRepositoryTest.java for D-1 to D-3, the order and the empty fixture, with fixtures in src/test/resources/deleted/:
  - `minimal.json` (three records, out of order, two sharing a `deleted_on` with codes of different lengths, such as `"10"` and `"9"`, so the test asserts text order (`"10"` first), which differs from numeric order; EC-011);
  - `empty.json`;
  - `invalid/not-json.json`, `invalid/not-an-array.json`, `invalid/record-not-an-object.json`, `invalid/missing-personal-code.json`, `invalid/personal-code-letters.json`, `invalid/numeric-personal-code.json` (a JSON number), `invalid/missing-key.json`, `invalid/null-required.json`, `invalid/unknown-key.json` (an `id` key), `invalid/string-boolean.json` and `invalid/impossible-date.json`.

  Each invalid case is a table row of file and expected message.

  Add src/test/java/…/jo/testsupport/DeletedFixtures.java, modelled on `LeaversFixtures`:
  - `properties(fixture)`;
  - `repository(deletedFixture)`, against empty People and leavers datasets;
  - `repository(deletedFixture, peopleFixture, leaversFixture)`, building the leavers repository against the same `peopleFixture`, so the three datasets are as start-up sees them.

### Route wiring

- [X] T011 Add `DELETED = "/api/v1/deleted"` to src/main/java/…/jo/config/ApiPaths.java. Register `DeclaredQueryParametersInterceptor` for `ApiPaths.DELETED` beside `ApiPaths.LEAVERS` in src/main/java/…/jo/config/WebConfig.java. Add `path.equals(ApiPaths.DELETED)` to `isDocumentedHere` in src/main/java/…/jo/config/OpenApiConfig.java, and update its Javadoc to name deleted records (R1). `PeopleOpenApiContractTest` and `LeaversOpenApiContractTest` must pass unedited.

**Checkpoint**: `./gradlew check -PskipOwasp` is green. The deleted fixture loads at start-up and nothing is served yet.

---

## Phase 3: User Story 1 - Integrator Finds People Deleted Since a Date (Priority: P1) 🎯 MVP

**Goal**: `GET /api/v1/deleted?deleted_since=…` returns the records deleted on or after the date, ordered by `deleted_on` then `personal_code`, as `{results, pagination}`.

**Independent Test**: `deleted_since=2000-01-01` returns all 40 on one page. `deleted_since={{deletedMidDate}}` returns exactly the 20 on or after it. `deleted_since=2999-01-01` returns none. Repeated requests are identical.

### Tests for User Story 1 (write first; see them fail)

- [X] T012 [P] [US1] Write src/test/java/…/jo/services/DeletedServiceTest.java (Mockito: repository, a real `QueryParameterParser`, `Paginator` and mapper). It covers:
  - inclusive filter (a record on `deleted_since` is included, EC-001);
  - order kept;
  - no match → empty results with `pages` 0;
  - `last_updated` ignored by the filter (EC-007);
  - parameters checked in the order `deleted_since`, `page`, `per_page` (EC-009).
- [X] T013 [P] [US1] Write src/test/java/…/jo/mappers/DeletedMapperTest.java (every field copied) and src/test/java/…/jo/domain/DeletedSerialisationTest.java:
  - exactly the keys `personal_code`, `deleted`, `deleted_on`, `last_updated`, in that order, and no `id` or `per_id`;
  - `deleted` a JSON boolean;
  - `personal_code` a JSON string;
  - dates as `YYYY-MM-DD`;
  - no null field.
- [X] T014 [P] [US1] Write src/test/java/…/jo/controllers/DeletedControllerTest.java (`@WebMvcTest`). It covers: `200`, `application/json`, body passed through from the service, and every parameter bound as a raw string and handed over unchanged.

### Implementation for User Story 1

- [X] T015 [US1] Create src/main/java/…/jo/mappers/DeletedMapper.java (MapStruct, `componentModel = "spring"`, `unmappedTargetPolicy = ERROR`, `DeletedRecord` → `DeletedResponse`).
- [X] T016 [US1] Create src/main/java/…/jo/services/DeletedService.java with:
  - constants `DELETED_SINCE`, `PAGE` and `PER_PAGE`;
  - `search(deletedSince, page, perPage)`: parse with `QueryParameterParser`, filter `!deletedOn.isBefore(since)`, `Paginator.paginate`, map (R6).
- [X] T017 [US1] Create src/main/java/…/jo/controllers/DeletedController.java, modelled on LeaversController, with:
  - `@RequestMapping(ApiPaths.DELETED)`, `@Tag(name = OpenApiConfig.PEOPLE_TAG, description = OpenApiConfig.PEOPLE_TAG_DESCRIPTION)` and `@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)`;
  - `searchDeleted` (`operationId = "searchDeleted"`, summary "Get deleted") as `@GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)`, with the three `@RequestParam(required = false) String` parameters documented per contracts/deleted-api.md;
  - `200` described "The found deleted users." and a `400` example using `OpenApiConfig.ERROR_EXAMPLE_START`/`END` with "deleted_since is required." (R7).

  Make T012–T014 pass.
- [X] T018 [US1] Write src/functionalTest/java/…/jo/testsupport/DeletedHttp.java (field list, codes in order, `MID_DATE` set to T007's `deletedMidDate` with a Javadoc naming the Postman variable, and GET helpers using `TestTarget`). AC-002's test asserts that `deleted_since=MID_DATE` returns exactly 20 records, each with `deleted_on` on or after it. Write the US1 scenarios AC-001 to AC-005 in src/functionalTest/java/…/jo/DeletedFunctionalTest.java, and the golden file src/functionalTest/resources/golden/deleted_default_page1.json (all 40). The tests include:
  - a repeat check: the same request sent 100 times in a row gives 100 identical bodies (SC-003);
  - the restart evidence for AC-004 and SC-003: every test run starts a new JVM and compares against the fixed golden file (say so in the test's Javadoc);
  - on a `200` response, the `X-Correlation-Id` sent is echoed, and one is generated when none is sent (FR-004).
- [X] T019 [P] [US1] Write src/integrationTest/java/…/jo/DeletedClockIndependenceIntegrationTest.java, following LeaversClockIndependenceIntegrationTest: identical responses with the clock set years apart (AC-004, SC-003).

**Checkpoint**: US1 works on its own. `./gradlew check -PskipOwasp` is green.

---

## Phase 4: User Story 2 - Integrator Pages Through Deleted Records (Priority: P1)

**Goal**: `page` and `per_page` page the results with 013's rules and pagination block.

**Independent Test**: Walk every page at sizes 1, 7, 15, 40 and 50: each record appears once, in order, and the block is right on every page.

- [X] T020 [P] [US2] Add paging cases to src/test/java/…/jo/services/DeletedServiceTest.java: defaults 1 and 50; past the last page; `per_page` above the match count; leading zeros (EC-004); `page` and `per_page` at 9223372036854775807 (EC-003).
- [X] T021 [US2] Add AC-006 to AC-009 and SC-002 to src/functionalTest/java/…/jo/DeletedFunctionalTest.java: a parameterised walk over sizes 1, 7, 15, 40 and 50, with the union equal to the whole ordered dataset; `page=2` at the default size returns `[]`. Add the golden file src/functionalTest/resources/golden/deleted_per_page15_page3.json (the last 10).

**Checkpoint**: US1 and US2 pass together.

---

## Phase 5: User Story 3 - Deleted People Agree With Office Holders and Leavers (Priority: P1)

**Goal**: No deleted record shares a `personal_code` with an office holder or a leaver, checked at start-up (D-7) and by the build (DG-7).

**Independent Test**: The configured People, leavers and deleted data share no `personal_code`.

- [X] T022 [P] [US3] Add D-7 cases to src/test/java/…/jo/repository/FixtureDeletedRepositoryTest.java first, using `DeletedFixtures.repository(…, PeopleFixtures.MINIMAL, LeaversFixtures.MINIMAL)`, with fixtures src/test/resources/deleted/invalid/clash-office-holder.json (a code from `people/minimal.json`) and clash-leaver.json (a code from `leavers/minimal.json`). Expected messages: "personal_code <code> is also an office holder's (deleted record <code>)" and "personal_code <code> is also a leaver's (deleted record <code>)". Add a case where empty People and leavers datasets accept any record. Real fixtures can't hold a code that belongs to both an office holder and a leaver, because leavers rule L-8 refuses it. So test the precedence in a new src/test/java/…/jo/repository/DeletedDatasetValidatorTest.java: call `DeletedDatasetValidator` directly with hand-built office-holder and leaver code sets that share a code, and assert that the office-holder message wins.
- [X] T023 [US3] Implement D-7 in src/main/java/…/jo/repository/DeletedDatasetValidator.java. Build the two code sets from `PeopleRepository.findAll()` (`OfficeHolder::getPersonalCode`) and `LeaversRepository.findAll()` (`LeaverRecord::getPersonalCode`) in `FixtureDeletedRepository`'s constructor, and check each record against them, office holders first, after its own rules (R3). Make T022 pass. Don't touch the People or leavers loaders (FR-037).
- [X] T024 [US3] Add AC-010 and AC-011 to src/functionalTest/java/…/jo/DeletedFunctionalTest.java: walk every page of the People search and the leavers search, and assert no returned `personal_code` is a deleted record's.
- [X] T025 [P] [US3] Create src/integrationTest/java/…/jo/DeletedStartupIntegrationTest.java with two clash cases: the context fails to start with `jo.deleted.fixture=classpath:deleted/clash-office-holder.json` (a record with `personal_code` 9100001) and with `classpath:deleted/clash-leaver.json` (8100001), and each cause message names the rule and the record. Put the fixtures in src/integrationTest/resources/deleted/.

**Checkpoint**: US1–US3 pass, and SC-004 holds.

---

## Phase 6: User Story 5 - Requests Without Valid Credentials Are Refused (Priority: P1)

**Goal**: The route returns `401` without a valid token, and authentication is checked first.

**Independent Test**: Call with no token and with a wrong token, each also with an otherwise invalid request.

- [X] T026 [US5] Add AC-017 and AC-018 to src/functionalTest/java/…/jo/DeletedFunctionalTest.java:
  - no header and an invalid token each give `401`, the fixed message, `WWW-Authenticate: Bearer` and no `results`;
  - an invalid token with a missing `deleted_since` still gives `401`;
  - an invalid token with `foo=1` still gives `401`.

**Checkpoint**: Every P1 story passes.

---

## Phase 7: User Story 4 - Invalid Requests Are Rejected (Priority: P2)

**Goal**: Every invalid request in the Error Scenario Summary returns its status and fixed message.

**Independent Test**: Send each row of the Error Scenario Summary.

- [X] T027 [P] [US4] Add rejection cases to src/test/java/…/jo/controllers/DeletedControllerTest.java:
  - `deleted_since` missing, empty, `yesterday`, `2025-06-01T00:00:00Z`, `2025-02-30` and a non-ASCII digit (`２０２５-01-01`);
  - `page=0`, `page=-1`, `page=1.5`, `page=abc`, an empty `page` and `page=9223372036854775808`;
  - the same values for `per_page`;
  - `foo=1`, `updated_since=2000-01-01`, `include_previous_appointments=true` and `left_since=2000-01-01` (EC-008);
  - a repeated `page`.

  Each case checks the `400` and the message from `ContractMessages`.
- [X] T028 [US4] Add AC-012 to AC-016 to src/functionalTest/java/…/jo/DeletedFunctionalTest.java over real HTTP:
  - the T027 classes;
  - `/api/v1/deleted/` and `/api/v1/deleted/x` → `404` "Resource not found.";
  - `POST` → `405`;
  - `Accept: text/plain` → `406`, including with no `deleted_since`, which still gives `406`, not `400` (EC-009);
  - `X-Correlation-Id` echoed and equal to `traceId` on errors (FR-004).

**Checkpoint**: SC-006 holds.

---

## Phase 8: User Story 6 - The Service Refuses a Broken Deleted Dataset (Priority: P2)

**Goal**: Rules D-4 to D-6 are enforced at start-up, naming the rule and the record. An empty fixture is valid.

**Independent Test**: Start against fixtures that each break one rule, and against `[]`.

- [X] T029 [P] [US6] Add D-4 to D-6 cases to src/test/java/…/jo/repository/FixtureDeletedRepositoryTest.java first, with fixtures in src/test/resources/deleted/invalid/: duplicate-personal-code.json, deleted-false.json, last-updated-before-deleted-on.json and two-broken.json (the first failure is reported, deterministically). Add an accepting case with src/test/resources/deleted/leading-zero-distinct.json: `"07100001"` and `"7100001"` together load as two records, ordered as text (EC-011).
- [X] T030 [US6] Implement D-4 to D-6 in src/main/java/…/jo/repository/DeletedDatasetValidator.java, in data-model § 4 order, **before** US3's D-7 check, so each record runs D-1 to D-7 in table order. Make T029 pass, and keep T022's D-7 cases green.
- [X] T031 [US6] Complete src/integrationTest/java/…/jo/DeletedStartupIntegrationTest.java:
  - `classpath:deleted/invalid-duplicate.json` refuses to start with `Invalid deleted fixture …: duplicate personal_code (deleted record <code>)`;
  - `classpath:deleted/empty.json` starts, and a search returns `200`, `"results": []` and `pages` `0` (AC-019, AC-020, EC-006).

  Put both fixtures in src/integrationTest/resources/deleted/.

**Checkpoint**: Every start-up rule is enforced and tested.

---

## Phase 9: User Story 7 - Existing Behaviour Is Unchanged (Priority: P2)

**Goal**: Every earlier response, golden file, start-up message and guard is unchanged.

**Independent Test**: The earlier suites and golden files are untouched and green.

- [X] T032 [P] [US7] Add a deleted case to src/integrationTest/java/…/jo/InternalFailureIntegrationTest.java, with a `@MockitoBean DeletedRepository`. `DeletedRepository.findAll()` throwing gives `500` "Internal server error." with the correlation ID and no internal detail (EC-010).
- [X] T033 [US7] Confirm `git diff --stat master -- src/functionalTest/resources/golden/ src/functionalTest/java/ src/main/java/…/jo/repository/` lists only new deleted-route files, that FixturePeopleRepositoryTest, FixtureLeaversRepositoryTest and `NoTypeSpecificCodeTest` (including `listedPeopleSourcesAreExactlyThePlannedOnes`) pass unedited (AC-021, AC-022, SC-008, FR-037). Record the result under Implementation notes in specs/018-deleted-api/plan.md.

**Checkpoint**: Every P2 story passes.

---

## Phase 10: User Story 8 - Documentation and Example Requests Cover the New Route (Priority: P3)

**Goal**: The route is fully described in OpenAPI and exercised by a Postman folder.

**Independent Test**: Fetch `/v3/api-docs`, and run newman against a running instance.

- [X] T034 [P] [US8] Add deleted assertions to src/test/java/…/jo/config/OpenApiConfigTest.java: the shared `401`, `406` and `500` and the correlation header are added to `/api/v1/deleted`, and paths such as `/api/v1/deleted_archive`, `/api/v1/deleted/{id}` and `/api/v1/delete` would not match.
- [X] T035 [US8] Write src/integrationTest/java/…/jo/DeletedOpenApiContractTest.java, modelled on LeaversOpenApiContractTest. It checks:
  - path, `operationId` `searchDeleted` and tag "People";
  - the three parameters with type, format, required, minimum and default;
  - `200` → `DeletedApiResponse` with `DeletedResponse` (four required properties, formats, no `id` or `per_id`) and `PaginationResponse`;
  - `400`, `401`, `406` and `500`;
  - a real response validates against the document (FR-053, AC-023).
- [X] T036 [US8] Add a "Deleted" folder after "Leavers" in postman/ctam-jomockapi.postman_collection.json, with the 21 requests of research R9. Each has tests for status, structure and key values, and uses only environment variables for environment values. The folder description says which requests assume the default dataset's counts. Insert it as text, so existing requests' formatting is untouched.
- [X] T037 [P] [US8] Add `deletedMidDate` (the value from T007, equal to `DeletedHttp.MID_DATE`) to postman/ctam-jomockapi.postman_environment.json, postman/ctam-jomockapi.preview.postman_environment.json, postman/ctam-jomockapi.aat.postman_environment.json and postman/ctam-jomockapi.prod.postman_environment.json. Keep `bearerToken` empty where it is empty now.

**Checkpoint**: Every story passes.

---

## Phase 11: Polish & Cross-Cutting Concerns

- [X] T038 [P] Write src/smokeTest/java/…/jo/DeletedSmokeTest.java, modelled on LeaversSmokeTest: p95 for a default search, every call `200`, with 002's bounds (SC-009). Add `deletedRecordsAreServed` to src/smokeTest/java/…/jo/DeploymentSmokeTest.java: a token-authenticated search returns `200` with `results` and `pagination` (FR-056).
- [X] T039 [P] Update README.md: a "Deleted" section after "Leavers" (the route, its parameters and errors, the dataset and its rules (DG and D), `JO_DELETED_FIXTURE`, D-11), DF-11 closed in the People and Leavers sections, the Postman `deletedMidDate` variable beside `leaversMidDate`, and the implemented-features list (FR-055).
- [X] T040 [P] Add a `018-deleted-api` entry to "Current repo state" in CLAUDE.md, in the style of the 017 entry: route, fixture, start-up rules, the two-dataset clash check, text identity, tests, D-11 and DF-11 closed. Update the 013 and 017 entries' DF-11 wording to say it is closed.
- [X] T041 [P] Update the DF-11 rows in specs/013-people-api/spec.md and specs/017-leavers-api/spec.md: deleted closed by 018. Add a one-line pointer to specs/018-deleted-api/contracts/deleted-api.md in specs/013-people-api/contracts/people-api.md.
- [X] T042 Run `./gradlew check -PskipOwasp` and `./gradlew smokeTest -Dperf.strict=true`. Record the per-suite counts, JaCoCo line and branch coverage and the strict p95 under Implementation notes in specs/018-deleted-api/plan.md.
- [X] T043 Run newman against `./gradlew bootRun`, using postman/ctam-jomockapi.postman_collection.json with postman/ctam-jomockapi.postman_environment.json, and record the request, assertion and failure counts under Implementation notes. Stop the app afterwards.
- [X] T044 Walk through specs/018-deleted-api/quickstart.md §§ 3–5 against `./start.sh`, fix any mismatch in the document or the code, and record the outcome under Implementation notes. Stop the app afterwards.

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (T001)**: none.
- **Foundational (T002–T011)**: after Setup. T002, T003, T005 and T006 can run in parallel. T004 comes after T003. T007 → T008. T009 needs T004, T005 and T007. T010 follows T009. T011 is independent of T007–T010. **Blocks every story.**
- **US1 (T012–T019)**: after Foundational. Tests T012–T014 come first, then T015 → T016 → T017, then T018 and T019.
- **US2 (T020–T021)**: after US1 (it needs the service and the functional class).
- **US3 (T022–T025)**: after Foundational. T024 needs US1's route.
- **US5 (T026)**: after US1.
- **US4 (T027–T028)**: after US1.
- **US6 (T029–T031)**: after Foundational and US3 (same validator). T031's empty-fixture search needs US1's route.
- **US7 (T032–T033)**: after US1.
- **US8 (T034–T037)**: after US1. T037 needs T007's `deletedMidDate`.
- **Polish (T038–T044)**: after every story. T042–T044 come last, in order.

### Story completion order

```text
Setup → Foundational → US1 (MVP) → { US2, US3, US5 } → { US4, US6, US7 } → US8 → Polish
```

US3 and US6 touch `DeletedDatasetValidator` and `FixtureDeletedRepositoryTest`, so do them one after the other. The functional stories (US2, US3, US4, US5) all edit `DeletedFunctionalTest`, so they also go one at a time.

### Parallel opportunities

- **Foundational:** T002, T003, T005 and T006 touch different files and can run together.
- **US1:** T012, T013 and T014 (three test classes) can run together, and so can T019 alongside T018.
- **Across stories:** T025 (integration), T032 (integration) and T034 (unit) touch different files from the functional tasks.
- **Polish:** T038, T039, T040 and T041 can run together.

## Parallel Example: User Story 1

```text
Task: "T012 [US1] DeletedServiceTest in src/test/java/…/jo/services/DeletedServiceTest.java"
Task: "T013 [US1] DeletedMapperTest and DeletedSerialisationTest"
Task: "T014 [US1] DeletedControllerTest in src/test/java/…/jo/controllers/DeletedControllerTest.java"
```

## Implementation Strategy

### MVP first (User Story 1)

1. Setup and Foundational.
2. US1: the route serves filtered, ordered deleted records.
3. **Stop and check**: `./gradlew check -PskipOwasp`, plus quickstart § 3 rows 1, 5 and 6.

### Incremental delivery

1. **US2:** paging, and with it SC-002.
2. **US3:** coherence with the People and leavers data, enforced at start-up (Clarifications Q1).
3. **US5, US4, US6 and US7:** security, rejections, start-up rules and regression.
4. **US8 and Polish:** documentation, Postman, smoke tests and the final gates.

### Notes

- Run `./gradlew check -PskipOwasp` at every checkpoint, and keep it green.
- Commit or push only when the user asks.
- Don't hard-code a token. Request-sending test code uses `TestTarget` and `TestTokens`.
