# Research: Leavers API

**Feature**: `017-leavers-api` | **Date**: 2026-12-18 | **Spec**: [spec.md](./spec.md)

The Technical Context has no open unknowns: the stack, layout and shared components are 013's. The decisions below settle how the leavers route reuses them, the one refactor that reuse needs, the start-up clash check, and the shape of the fixture.

## R1 — What is reused unchanged, and what is extended

**Decision**: The leavers route is built from 013's components with no change to their behaviour:

| Component | Use |
|-----------|-----|
| `services/QueryParameterParser` | `requiredDate("left_since", …)`, `positiveWholeNumber("page", …, 1)`, `positiveWholeNumber("per_page", …, 50)`. Messages are built from the parameter's name, so "left_since is required." and "left_since must be a valid date." need no new code. |
| `services/Paginator`, `PageRequest`, `Page`, `domain/PaginationResponse` | Unchanged. `PaginationResponse`'s Javadoc already names leavers as a user. |
| `filters/DeclaredQueryParametersInterceptor` | Unchanged. It reads the route's `@RequestParam` names, so registering `ApiPaths.LEAVERS` is the whole change (FR-015, FR-016). |
| `repository/StrictFixtureJson`, `util/StrictFormats` | Unchanged: strict binding, strict dates, ASCII digits, lower-case UUIDs. |
| `exceptions/*`, `GlobalExceptionHandler`, `ErrorResponseFactory` | Unchanged: every leavers error is an existing exception (`InvalidQueryParameterException`, `UndefinedQueryParameterException`, `RepeatedQueryParameterException`) or an existing framework path (`404`, `405`, `406`, `500`). No new exception class. |
| `BearerTokenAuthenticationFilter`, `CorrelationIdFilter` | Unchanged: both already cover every path under `/api/`. |

Three small extensions, each a single line or constant:

- `config/ApiPaths`: `LEAVERS = "/api/v1/leavers"`.
- `config/WebConfig`: register the declared-parameters interceptor for `ApiPaths.LEAVERS`.
- `config/OpenApiConfig.isDocumentedHere`: add `path.equals(ApiPaths.LEAVERS)`, so the operation gets the shared `401`, `406` and `500` responses and the correlation headers (FR-053).

**Rationale**: Principle III and FR-020. 013 designed these components for DF-11, and they carry no People names.

**Alternatives considered**: A leavers-specific parameter parser or pager. Rejected: duplication, and the spec requires identical rules (FR-010, FR-013).

## R2 — Sharing fixture validation with People

**Decision**: Move three private pieces of the People loader into package-private classes in `repository/`, with People's behaviour and messages unchanged:

- `FixtureRuleException` (now nested in `PeopleDatasetValidator`) becomes a top-level package-private class.
- The key-shape check (`Kind`, `Key`, `keys(…)`, `checkKeys(…)`, `hasKind(…)`) moves into `FixtureShape`. `checkKeys` takes a function that turns a rule into the exception, so People keeps its "(office holder <id>)" suffix and leavers get "(leaver <id>)".
- `FixturePeopleRepository.readArray` moves into `FixtureShape.readArray(fixture, resourceLoader, mapper, "office holders")`, so the "must be a JSON array of …" message names what each fixture holds.

`LeaversDatasetValidator` then has only the leavers rules (data-model.md § 4).

**Rationale**: The leaver record is flat and small, but the same 40 lines of key checking would otherwise be copied (Principle III). The existing `FixturePeopleRepositoryTest` pins every People message from its invalid fixtures, so it proves the move changes nothing.

**Alternatives considered**:
- Copy the key check into the leavers validator: rejected, duplication.
- A general fixture-schema framework (declarative rules, cross-record constraints): rejected, more than two flat-or-nested fixtures need (Principle XII).
- Bind with Jackson only and skip the JSON-tree shape check: rejected. A bound record can't tell a missing key from a `null`, and the spec requires every field present and non-null (FR-021, FR-036).
- Also move `FixtureReferenceDataRepository`'s own array reader ("must be a JSON array of records") into `FixtureShape`: deferred. It predates 017, its messages differ, and changing it would change 002's start-up messages, which is outside this feature (FR-050). It is left for a later clean-up.

## R3 — The clash check at start-up

**Decision**: `FixtureLeaversRepository` takes `PeopleRepository` in its constructor. Spring therefore builds and validates the People data first, and the leavers validator receives the People `id`, `per_id` and `personal_code` sets (from `findAll()`). A leaver that matches any of them breaks rule L-8 and stops start-up: "Invalid leavers fixture <location>: per_id 900001 is also an office holder's (leaver <id>)".

- An empty People fixture gives empty sets, so nothing can clash.
- An invalid People fixture stops start-up before the leavers are read, with 013's message.

**Rationale**: Clarifications Q2 (Option A). Taking the dependency in the constructor makes the order explicit, with no `@DependsOn` and no ordering annotation. The check is three set lookups per leaver.

**Alternatives considered**:
- A separate start-up bean (`ApplicationRunner`) that compares both repositories: rejected. It would run after the context is up, so a broken pair would briefly serve, and the failure would come from a different place than every other fixture rule.
- Checking only in the build test: rejected by the user (Clarifications Q2).

## R4 — Configuration

**Decision**: A new `config/LeaversProperties` record, bound to `jo.leavers`, with one required setting:

```yaml
jo:
  leavers:
    # The leavers fixture (017 FR-030). Override with JO_LEAVERS_FIXTURE, e.g. file:/path/to/leavers.json.
    fixture: ${JO_LEAVERS_FIXTURE:classpath:people/leavers.json}
```

It is validated like `PeopleProperties` (`@Validated`, `@NotBlank`). There are no reference types, because leavers name no reference data (FR-051). There is no reference date either, because the route never compares dates with it (spec Assumptions).

**Rationale**: Principle X. The fixture sits beside `office_holders.json` because both are People-tag data. The explicit environment-variable placeholder follows `jo.people`.

**Alternatives considered**: Adding `leavers-fixture` under `jo.people`. Rejected: `PeopleProperties` is a validated record whose settings all concern office holders, and a separate prefix keeps each fixture's owner obvious.

## R5 — The fixture

**Decision**: `src/main/resources/people/leavers.json` holds 60 records, generated once by a throwaway script kept outside the repository (as 013 did), with a fixed seed. The generation rules (data-model.md § 3) are:

- **Identifiers**: `per_id` from 800001 to 800060, and `personal_code` as seven digits from 8100001 upward in steps of 7. Both ranges are disjoint from 013's (900001–900120; 9100001 upward). `id` values are version-4 UUIDs from the seed.
- **Dates**: `left_on` between 2019-01-01 and 2025-12-31, all on or before the reference date 2026-01-01 (Clarifications Q3). That covers 7 calendar years (at least 5 required) and every month of the year, with at least two leavers sharing a `left_on`. `last_updated` is the same day as `left_on` for at least 10 leavers, and 1 to 180 days later for at least 10.
- **Records**: `leaver` is `true` throughout, and keys are in the contract's order.

**Rationale**: FR-031 to FR-035. Ranges disjoint from 013's make FR-034 hold by construction, and the build test still checks it independently. Dates up to 180 days after a 2025 `left_on` may pass 2026-01-01, which the spec allows for `last_updated`.

**Alternatives considered**: Deriving leavers from 013's generator or seed. Rejected: no tie to 013's data is wanted (Clarifications Q1), and it would couple the two fixtures' regeneration.

## R6 — Order and filtering

**Decision**: The repository holds the leavers sorted by (`left_on`, `id`) once, at load. `LeaversService.search` parses the three parameters in the contract's order (`left_since`, `page`, `per_page`; EC-009), keeps the leavers whose `left_on` is not before `left_since`, pages them with `Paginator`, and maps each with `LeaversMapper`.

**Rationale**: The same shape as `PeopleService.search`. With 60 records a linear filter costs microseconds; 013 measured strict p95 ≤ 5 ms on 120 far larger records (013 research R11), so SC-009 needs no index.

**Alternatives considered**: Binary search on `left_on`. Rejected: no measurable gain at this size (Principle XII).

## R7 — OpenAPI

**Decision**: `LeaversController` and `PeopleController` both take their `@Tag` from two constants in `OpenApiConfig`, `PEOPLE_TAG` ("People") and `PEOPLE_TAG_DESCRIPTION`, so both appear in one group with one description (FR-002). `PeopleController` switches to the constants with no change to the generated document. It also carries `@SecurityRequirement(OpenApiConfig.BEARER_AUTH)`. The one operation is `operationId = "searchLeavers"`, summary "Get leavers", with:

- `left_since`: `string`, `format: date`, required, example `2023-01-01`;
- `page` and `per_page`: `integer`, `int64`, minimum 1, defaults 1 and 50, as for People;
- `200`: `LeaverApiResponse`;
- `400`: the shared `ErrorResponse`, with example message "left_since is required.".

The shared `401`, `406` and `500` and the correlation headers come from the extended customiser (R1). `LeaverResponse` documents each field's type, format and example, all required. `LeaverApiResponse` reuses the `PaginationResponse` schema.

**Rationale**: FR-053, Principle XVIII. One shared definition means the two controllers can never give springdoc conflicting descriptions for the same tag (Principle III).

**Alternatives considered**: A separate "Leavers" tag. Rejected: the Swagger groups the route under "People" (FR-002).

## R8 — Tests

**Decision**: A test for every requirement, following 013's split by suite:

- **Unit and `@WebMvcTest`** (`src/test`):
  - `LeaversControllerTest`, `LeaversServiceTest`, `LeaversMapperTest` and `LeaversSerialisationTest` (exact keys and types);
  - `FixtureLeaversRepositoryTest`: every L-rule, with invalid fixtures under `src/test/resources/leavers/invalid/`;
  - `LeaversFixtureRulesTest`: every LG-rule, plus FR-034 against `office_holders.json`, and FR-035's bound with the reference date read from `application.yml`;
  - `LeaversPropertiesTest`;
  - additions to `OpenApiConfigTest`.
  - `FixturePeopleRepositoryTest` must pass unchanged, which proves R2.
- **Integration**:
  - `LeaversOpenApiContractTest`;
  - `LeaversStartupIntegrationTest`: a duplicate id refuses to start; a clash with the configured People data refuses to start; an empty fixture starts and serves `[]`;
  - a leavers case in `InternalFailureIntegrationTest` (`500` exposes nothing);
  - `LeaversClockIndependenceIntegrationTest`: the clock moved years apart gives identical responses (SC-003).
- **Functional**:
  - `LeaversFunctionalTest`, covering AC-001 to AC-024 over real HTTP, with `testsupport/LeaversHttp`;
  - golden files `leavers_default_page1.json` and `leavers_all.json` (`per_page=60`).
- **Smoke**:
  - `LeaversSmokeTest` (SC-009: default search and `per_page=60`);
  - `DeploymentSmokeTest.leaversAreServed` (FR-056).
- **Test fixtures**: `ContractPaths.LEAVERS` and the leavers messages in `ContractMessages`.

**Rationale**: Principle XI and SC-001. The split and helpers match 013, so a reader finds each kind of test where they expect it.

## R9 — Postman

**Decision**: Add a "Leavers" folder after "People", with 21 requests:
- **Successful searches**: defaults; page 2; page 3 (past the end); `left_since={{leaversMidDate}}`; `left_since=2999-01-01` (no matches); `per_page=60`.
- **Parameter errors**: missing, empty, malformed, date-time and non-existent `left_since`; bad `page`; bad `per_page`.
- **Undefined and repeated parameters**: `foo=1`; `include_previous_appointments=true` (undefined on this route); a repeated `page`.
- **Path and protocol errors**: trailing slash; `POST`; `Accept: text/plain`.
- **Credentials**: no token; an invalid token.

Every environment file (local, preview, AAT, prod) gains `leaversMidDate`, a date inside the dataset's range that is fixed once the fixture is generated.

**Rationale**: Principle XVII and FR-054. A mid date in the environment lets a filtered search observe filtering without hard-coding a value.

## R10 — The type-specific-code guard

**Decision**: No change to `NoTypeSpecificCodeTest`. None of the leavers sources, field names or configuration keys (`leaver`, `left_on`, `left_since`, `per_id`, `personal_code`, `last_updated`) contains a reference-data type name, and none joins the reviewed People list (`PEOPLE_SOURCES`, pinned by `listedPeopleSourcesAreExactlyThePlannedOnes`). The moved `FixtureShape` and `FixtureRuleException` carry no type names either; `PeopleDatasetValidator` stays on the list.

**Rationale**: FR-051, AC-022.
