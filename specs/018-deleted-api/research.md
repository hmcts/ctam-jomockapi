# Research: Deleted API

**Feature**: `018-deleted-api` | **Date**: 2026-12-22 | **Spec**: [spec.md](./spec.md)

The Technical Context has no open unknowns: the stack, layout and shared components are 013's and 017's. The decisions below settle how the deleted route reuses them, how a record with no `id` is identified, the start-up clash check against two datasets, and the shape of the fixture.

## R1 — What is reused unchanged, and what is extended

**Decision**: The deleted route is built from 013's and 017's components with no change to their behaviour:

| Component | Use |
|-----------|-----|
| `services/QueryParameterParser` | `requiredDate("deleted_since", …)`, `positiveWholeNumber("page", …, 1)`, `positiveWholeNumber("per_page", …, 50)`. Messages are built from the parameter's name, so "deleted_since is required." and "deleted_since must be a valid date." need no new code. |
| `services/Paginator`, `PageRequest`, `Page`, `domain/PaginationResponse` | Unchanged. |
| `filters/DeclaredQueryParametersInterceptor` | Unchanged. It reads the route's `@RequestParam` names, so registering `ApiPaths.DELETED` (exact path) is the whole change (FR-015, FR-016). |
| `repository/FixtureShape`, `repository/FixtureRuleException` (017 R2) | Unchanged: `readArray(…, "deleted records")` for D-1, `keys(…)` and `checkKeys(…)` for D-3. |
| `repository/StrictFixtureJson`, `util/StrictFormats` | Unchanged: strict binding, strict dates, ASCII digits (`isDigits` is `^[0-9]+$`). |
| `exceptions/*`, `GlobalExceptionHandler`, `ErrorResponseFactory` | Unchanged: every error is an existing exception (`InvalidQueryParameterException`, `UndefinedQueryParameterException`, `RepeatedQueryParameterException`) or an existing framework path (`404`, `405`, `406`, `500`). No new exception class. |
| `BearerTokenAuthenticationFilter`, `CorrelationIdFilter` | Unchanged: both already cover every path under `/api/`. |
| `OpenApiConfig.PEOPLE_TAG`, `PEOPLE_TAG_DESCRIPTION` (017 R7) | The new controller's `@Tag`, so the route joins the "People" group with one description (FR-002). |

Three one-line extensions:

- `config/ApiPaths`: `DELETED = "/api/v1/deleted"`.
- `config/WebConfig`: register the declared-parameters interceptor for `ApiPaths.DELETED`, beside `ApiPaths.LEAVERS`.
- `config/OpenApiConfig.isDocumentedHere`: add `path.equals(ApiPaths.DELETED)`, so the operation gets the shared `401`, `406` and `500` responses and the correlation headers (FR-053).

**Rationale**: Principle III and FR-020. These components were built for exactly this reuse (013 DF-11, 017 R2), and none carries a People or leavers name.

**Alternatives considered**: A deleted-specific parser, pager or shape check. Rejected: duplication, and the spec requires identical rules (FR-010, FR-013).

## R2 — Identifying a record with no `id`

**Decision**: `personal_code` is the record's identity everywhere: uniqueness (D-4), the clash check (D-7), the tie-break order (FR-012) and start-up messages ("(deleted record 7100001)"). It is compared as exact text (`String.equals`, `String.compareTo`), never parsed as a number (spec Clarifications Q2, EC-011). When a record isn't an object, or its `personal_code` is missing, not a string or not ASCII digits, the message names its position instead (D-2), as 017's L-2 does for a missing or malformed `id`.

**Rationale**: The `DeletedResponse` schema has no other identifier (spec Assumptions). Text comparison matches how 013 and 017 already compare codes, and `String.compareTo` on ASCII digits is code-unit order, so the default data's equal-length codes sort numerically as well.

**Alternatives considered**:
- Adding a hidden `id` to the fixture for diagnostics only: rejected. The fixture would no longer mirror the response (FR-021), and a key not served invites drift.
- Numeric comparison (`Long.parseLong`): rejected by the user (Clarifications Q2); it would also fail on codes longer than 18 digits, which the contract doesn't forbid.

## R3 — The clash check at start-up, against two datasets

**Decision**: `FixtureDeletedRepository` takes `PeopleRepository` and `LeaversRepository` in its constructor. Spring therefore builds and validates the People data, then the leavers (which themselves depend on People, 017 R3), before the deleted records are read. The validator receives two sets of personal codes: the office holders' (`OfficeHolder::getPersonalCode`) and the leavers' (`LeaverRecord::getPersonalCode`). A record that matches either breaks rule D-7 and stops start-up:

```text
Invalid deleted fixture <location>: personal_code 9100001 is also an office holder's (deleted record 9100001)
Invalid deleted fixture <location>: personal_code 8100001 is also a leaver's (deleted record 8100001)
```

The office-holder check runs first. Empty People or leavers fixtures give empty sets, so nothing can clash with them. An invalid People or leavers fixture stops start-up first, with its own message. The People and leavers repositories and their rules don't change (FR-037): neither learns about deleted records.

**Rationale**: Clarifications Q1 (Option A), and the pattern 017 R3 set: constructor dependencies make the order explicit with no `@DependsOn`, and a broken set of fixtures never serves.

**Alternatives considered**:
- Adding a deleted-records check to the leavers validator instead: rejected. It would change 017's start-up behaviour (FR-037, FR-050) and create a cycle-prone dependency from leavers to deleted.
- An `ApplicationRunner` comparing all three repositories: rejected for the same reasons as 017 R3 (the app would briefly serve a broken set, and the failure would come from a different place than every other fixture rule).

## R4 — Configuration

**Decision**: A new `config/DeletedProperties` record, bound to `jo.deleted`, with one required setting:

```yaml
jo:
  deleted:
    # The deleted-records fixture (018 FR-030). Override with JO_DELETED_FIXTURE, e.g. file:/path/to/deleted.json.
    fixture: ${JO_DELETED_FIXTURE:classpath:people/deleted.json}
```

It is validated like `LeaversProperties` (`@Validated`, `@NotBlank`). It has no reference types and no reference date, for the same reasons as 017 R4.

**Rationale**: Principle X. The fixture sits beside `office_holders.json` and `leavers.json` because all three are People-tag data, and a separate prefix keeps each fixture's owner obvious, as 017 decided.

**Alternatives considered**: Putting `deleted-fixture` under `jo.leavers` or `jo.people`. Rejected for 017 R4's reason.

## R5 — The fixture

**Decision**: `src/main/resources/people/deleted.json` holds 40 records (Clarifications Q3), generated once by a throwaway script kept outside the repository with a fixed seed, as 013 and 017 did. The generation rules (data-model.md § 3) are:

- **Identifiers**: `personal_code` as seven digits, 7100001 upward in steps of 7 (7100001 to 7100274). That range is disjoint from the office holders' (currently 9100001–9100834) and the leavers' (8100001–8100414), and every code has the same length and no leading zero (FR-032).
- **Dates**: `deleted_on` between 2019-01-01 and 2025-12-31, on or before the People reference date 2026-01-01, covering at least 5 calendar years and every month of the year, with at least two records sharing a `deleted_on` (EC-002). `last_updated` equals `deleted_on` for at least 8 records and is 1 to 180 days later for at least 8.
- **Records**: `deleted` is `true` throughout, and keys are in the contract's order.

The generator also picks `deletedMidDate`: a `deleted_on` with 20 records on or after it and 20 before (R9).

**Rationale**: FR-031 to FR-035. A disjoint range makes FR-034 hold by construction, and the build test still checks it independently (DG-7).

**Alternatives considered**:
- Codes with leading zeros or mixed lengths, to exercise text ordering: rejected for the default data (FR-032); unit tests cover text ordering with small built datasets instead.
- 60 records (two default pages): rejected by the user (Clarifications Q3).

## R6 — Order and filtering

**Decision**: The repository holds the records sorted by (`deleted_on`, `personal_code`) once, at load. `DeletedService.search` parses the three parameters in the contract's order (`deleted_since`, `page`, `per_page`; EC-009), keeps the records whose `deleted_on` is not before `deleted_since`, pages them with `Paginator`, and maps each with `DeletedMapper`.

**Rationale**: The same shape as `LeaversService.search`. 017 measured strict p95 of 1 ms on 60 records, so 40 needs no index (SC-009).

**Alternatives considered**: Binary search on `deleted_on`. Rejected: no measurable gain at this size (Principle XII).

## R7 — OpenAPI

**Decision**: `DeletedController` takes `@Tag(name = OpenApiConfig.PEOPLE_TAG, description = OpenApiConfig.PEOPLE_TAG_DESCRIPTION)` and `@SecurityRequirement(OpenApiConfig.BEARER_AUTH)`. The one operation is `operationId = "searchDeleted"`, summary "Get deleted", with:

- `deleted_since`: `string`, `format: date`, required, example `2023-01-01`;
- `page` and `per_page`: `integer`, `int64`, minimum 1, defaults 1 and 50, as for People and leavers;
- `200`: `DeletedApiResponse`, described "The found deleted users." (the Swagger's wording);
- `400`: the shared `ErrorResponse`, with example message "deleted_since is required.".

The shared `401`, `406` and `500` and the correlation headers come from the extended customiser (R1). `DeletedResponse` documents each field's type, format and example, all required. `DeletedApiResponse` reuses the `PaginationResponse` schema. The schema names match the Swagger's (`DeletedResponse`, `DeletedApiResponse`).

**Rationale**: FR-053, Principle XVIII; the shared tag constants come from 017 R7.

**Alternatives considered**: A separate "Deleted" tag. Rejected: the Swagger groups the route under "People" (FR-002).

## R8 — Tests

**Decision**: A test for every requirement, following 017's split by suite:

- **Unit and `@WebMvcTest`** (`src/test`):
  - `DeletedControllerTest`, `DeletedServiceTest`, `DeletedMapperTest` and `DeletedSerialisationTest` (exact keys, order and types; no `id` or `per_id`);
  - `FixtureDeletedRepositoryTest`: every D-rule, with invalid fixtures under `src/test/resources/deleted/invalid/`, and the held order, including the text tie-break between codes of different lengths (EC-011);
  - `DeletedFixtureRulesTest`: every DG-rule, including DG-7 against `office_holders.json` and `leavers.json`, and FR-035's bound with the reference date read from `application.yml`;
  - `DeletedPropertiesTest`;
  - additions to `OpenApiConfigTest`.
  - `FixturePeopleRepositoryTest` and `FixtureLeaversRepositoryTest` must pass unchanged (FR-037).
- **Integration**:
  - `DeletedOpenApiContractTest`;
  - `DeletedStartupIntegrationTest`: a duplicate `personal_code` refuses to start; a clash with the configured People data refuses to start; a clash with the configured leavers data refuses to start; an empty fixture starts and serves `[]`;
  - a deleted case in `InternalFailureIntegrationTest` (`500` exposes nothing);
  - `DeletedClockIndependenceIntegrationTest` (SC-003).
- **Functional**:
  - `DeletedFunctionalTest`, covering AC-001 to AC-024 over real HTTP, with `testsupport/DeletedHttp`. AC-011 walks every People and leavers page and checks no returned code is a deleted record's.
  - golden files `deleted_default_page1.json` (all 40) and `deleted_per_page15_page3.json` (the last 10).
- **Smoke**:
  - `DeletedSmokeTest` (SC-009: the default search);
  - `DeploymentSmokeTest.deletedRecordsAreServed` (FR-056).
- **Test fixtures**: `ContractPaths.DELETED` and the `deleted_since` messages in `ContractMessages`.
- **`InternalFailureIntegrationTest`** gains a `@MockitoBean DeletedRepository`, as 017 added one for leavers.

**Rationale**: Principle XI and SC-001. The split and helpers match 013 and 017.

## R9 — Postman

**Decision**: Add a "Deleted" folder after "Leavers", with 21 requests:

- **Successful searches**: defaults (all 40 on one page); `per_page=15&page=3` (the last 10); `page=2` (past the end at the default size); `deleted_since={{deletedMidDate}}`; `deleted_since=2999-01-01` (no matches); `per_page=40`.
- **Parameter errors**: missing, empty, malformed, date-time and non-existent `deleted_since`; bad `page`; bad `per_page`.
- **Undefined and repeated parameters**: `foo=1`; `left_since=2000-01-01` (undefined on this route); a repeated `page`.
- **Path and protocol errors**: trailing slash; `POST`; `Accept: text/plain`.
- **Credentials**: no token; an invalid token.

Every environment file (local, preview, AAT, prod) gains `deletedMidDate`, fixed once the fixture is generated.

The filtered request asserts only what holds for any fixture (every `deleted_on` on or after the date, results length equal to `pagination.results`). The default-data requests assert the default dataset's counts, as People and leavers do, and the folder description says so (the review note on 017's collection).

**Rationale**: Principle XVII and FR-054.

## R10 — The type-specific-code guard

**Decision**: No change to `NoTypeSpecificCodeTest`. None of the deleted sources, field names or configuration keys (`deleted`, `deleted_on`, `deleted_since`, `personal_code`, `last_updated`) contains a fragment in its list (`appointment`, `base_location`, `contract_type`, `gender`, `judiciary_role`, `location`, `jurisdictions`, `tickets`, `ticket_categories`, `ticket_category_type`), and none joins `PEOPLE_SOURCES`.

Comments must avoid the fragments too: 017's first run caught "appointments" in an example and "location" in "the fixture's location". New files say "the fixture's resource name" instead.

**Rationale**: FR-051, AC-022.
