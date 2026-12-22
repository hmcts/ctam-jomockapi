# Feature Specification: Deleted API

**Feature Branch**: `018-deleted-api`

**Created**: 2026-12-22

**Status**: Draft

**Input**: User description: "018 — Deleted API. Add GET /api/v1/deleted (E-Links contract: GET /api/v5/deleted, "Get deleted", People tag, DeletedController; see joh-elinks-api/swagger-ui-elinks-api-v5.pdf, local-only and gitignored, never a build input), serving synthetic judicial office holders whose records have been deleted. This closes the last half of 013's DF-11 (017 closed leavers), so no People-tag route is left unserved. Contract (Swagger): query parameters deleted_since (required string, "Only return people that have been deleted since this date"), per_page (number, optional, "The number of records to return. Defaults to 50.") and page (number, optional, "The page to paginate from. Defaults to 1."). 200 "The found deleted users", application/json: DeletedApiResponse { results: [DeletedResponse], pagination } (both required), where DeletedResponse has exactly personal_code, deleted, deleted_on and last_updated, all required [...]. 401 "Unauthorized. Invalid or missing token." Unlike LeaverResponse, DeletedResponse has no id and no per_id [...]. Behaviour: deleted_since follows 013's updated_since rules and 017's left_since rules exactly [...] and is inclusive [...]. Order by ascending deleted_on, then ascending personal_code (the only identifier), before paging. page and per_page follow 013's rules [...]. Undefined or repeated query parameters return 400 [...]. Results never depend on the system clock (Principle V). Reuse, don't duplicate (Principle III) [...]. Statuses the Swagger doesn't document (400, 404, 405, 406, 500) use the shared error contract [...]; record that as contract deviation D-11 for this route. Data: a checked-in, entirely synthetic fixture [...], about 40 deleted people [...]. Coherent with 013's office holders and 017's leavers (DF-11) [...]. Validate any configured fixture at start-up [...] and refuse to start naming the rule and the record [...]. An empty fixture is valid. Tests and artefacts: unit, integration (including the OpenAPI contract [...]), functional acceptance scenarios over real HTTP with golden files, a smoke check (and DeploymentSmokeTest), a fixture rules test, Postman requests in a "Deleted" folder [...], and README and CLAUDE.md updates. NoTypeSpecificCodeTest must still pass. No change to existing routes." (Full description: see the feature's `/speckit-specify` invocation; the elided parts are restated in the sections below.)

## Context

Feature `013` served the two People routes that return current office holders and built reusable components for paginated searches: pagination, the query-parameter rules and the strict fixture reader. It deferred the other two routes under the Swagger's "People" tag as **DF-11**: leavers and deleted people. Feature `017` served the leavers route and closed DF-11 for it, moving the fixture-shape checks into a shared place on the way. DF-11 stays open for the deleted route: the later feature "MUST reuse the same pagination and query-parameter components and draw deleted people from a dataset coherent with both the office holders and the leavers".

This feature serves the deleted route: a paginated search for people whose records have been deleted, filtered by the date of deletion. With it, every route under the Swagger's "People" tag is served and DF-11 is closed.

That shapes the feature:

- **The smallest record yet, a familiar search** (FR-001 to FR-018). A deleted record carries four fields and, unlike a leaver, no `id` or `per_id`: `personal_code` is its only identifier. The search behaves exactly like 017's leavers search, with `deleted_since` in place of `left_since`, filtering on `deleted_on`.
- **Nothing rebuilt** (FR-020). Paging, parameter checks, fixture-shape checks, error responses, authentication and correlation IDs come from what 013 and 017 built.
- **New data, entirely synthetic and coherent with 013 and 017** (FR-030 to FR-037). A checked-in fixture of 40 deleted people, none sharing a `personal_code` with any of 013's 120 current office holders or 017's 60 leavers.
- **The rest of the mock is unchanged** (FR-050). Every existing route and response behaves exactly as before.

Everything already established for business endpoints applies to the deleted route unchanged and is not restated here except where this feature tests it: bearer-token authentication, correlation IDs, the shared error response shape, exact path matching, `405`/`406` handling and the `500` fallback.

## Clarifications

### Session 2026-12-22

- Q: Are deleted people separate from the current office holders and leavers, or may some deleted records belong to people also served as leavers? → A: Separate people: no `personal_code` is shared with any office holder or leaver; start-up refuses a clash against the configured People and leavers datasets, and the build test checks the default datasets (FR-034, FR-036, AC-010, AC-011, AC-019).
- Q: Are `personal_code` values compared as exact text or as numbers? → A: Exact text everywhere (uniqueness, the clash check and tie order), as 013 and 017 compare them; the default dataset uses equal-length codes with no leading zero (EC-011, FR-012, FR-032).
- Q: How many deleted records does the default dataset hold? → A: 40: every record on one default page, with multi-page behaviour tested through smaller `per_page` values such as 15 (FR-031, AC-006, SC-002).

## Behavioural Reference

The supplied E-Links Swagger (`swagger-ui-elinks-api-v5.pdf`, "People" section, `GET /api/v5/deleted` and the `DeletedResponse` and `DeletedApiResponse` schemas) defines the following. It gives no field types; the types below are inferred from its example and match 013's and 017's for the same fields (Records).

| Aspect | E-Links reference behaviour | This mock |
|--------|-----------------------------|-----------|
| Route | `GET /api/v5/deleted` ("Get deleted") | `GET /api/v1/deleted` (the project's base path, as for People, leavers and reference data) |
| Parameters | `deleted_since` (required string, "Only return people that have been deleted since this date."), `per_page` (number, "The number of records to return. Defaults to 50. Optional"), `page` (number, "The page to paginate from. Defaults to 1. Optional") | Same; validation rules in FR-010 to FR-016 |
| 200 body | "The found deleted users", `application/json`: `DeletedApiResponse` with `results` (array of `DeletedResponse`) and `pagination`, both required | Same |
| `DeletedResponse` | `personal_code`, `deleted`, `deleted_on`, `last_updated`, all required; no `id`, no `per_id` | Same, with the types in Records |
| `pagination` | `PaginationResponse`: `results`, `pages`, `current_page`, `results_per_page`, `more_pages` | Same, all required, shared with People and leavers |
| 401 | "Unauthorized. Invalid or missing token." | Same |
| Validation errors, unsupported method or media type, 5xx | **Not documented** | The project's shared error contract (D-11, Error Scenario Summary) |

The Swagger's example gives every record the same `personal_code` ("1234567890") and the same dates (`2027-01-24`); it is illustrative, and this mock's records are unique (FR-032). Its example pagination block writes `"more pages"` with a space and lists only two fields; the `PaginationResponse` schema, which requires `more_pages` and four other fields, is authoritative, as for People and leavers.

### Contract Deviations

Per the constitution's Governance section, intentional deviations from the E-Links contract are recorded here:

| # | Deviation | Reason | Type |
|---|-----------|--------|------|
| D-11 | The deleted route returns `400`, `404`, `405`, `406` and `500` in the shared `ErrorResponse` shape for cases the Swagger doesn't document (Error Scenario Summary) | The Swagger documents only `200` and `401`. A mock that accepted invalid parameters would hide integration bugs (Principle VI); the shared shape is required by Principle IX. The same reasoning as 013's D-7 for the People routes and 017's D-10 for leavers. | Permanent, scope-justified; to be revisited if real E-Links error behaviour becomes known |

No other deviation applies. Field names, nesting and required flags follow the Swagger exactly; the inferred types are not deviations, since the Swagger states none.

### Deferred Items

| # | Item | Status after this feature |
|---|------|---------------------------|
| DF-11 | Leavers and deleted (013) | Leavers closed by 017. **Deleted closed** by this feature (FR-020, FR-034), so DF-11 is closed in full and no People-tag route is left unserved. |

This feature opens no new deferred item.

## User Scenarios & Testing *(mandatory)*

The actors are the **integrator** (a team testing a client of the E-Links People API against this mock) and the **maintainer** (who owns this repository).

### User Story 1 - Integrator Finds People Deleted Since a Date (Priority: P1)

An integrator syncing office holders asks for everyone whose record has been deleted since a date, so their client can remove those people, and gets back only those records, in a stable order.

**Why this priority**: Finding deleted records by date is the route's only purpose; without it the endpoint has no value.

**Independent Test**: Request the search with a `deleted_since` earlier than every record, and with one in the middle of the range, and check the counts, the order and that every returned record was deleted on or after the date.

**Acceptance Scenarios**:

1. **AC-001**: **Given** valid authentication, **When** the caller sends `GET /api/v1/deleted?deleted_since=<a date before every record>`, **Then** the response is `200 OK`, `application/json`, with exactly two top-level fields, `results` and `pagination`; `results` holds every deleted record (the dataset is smaller than the default page size) and `pagination.results` equals the dataset size.
2. **AC-002**: **Given** valid authentication, **When** `deleted_since` is a date inside the dataset's range, **Then** only records whose `deleted_on` is on or after it are counted and returned, and `pagination.results` equals that count.
3. **AC-003**: **Given** valid authentication, **When** `deleted_since` is later than every `deleted_on`, **Then** the response is `200 OK` with `"results": []`, `pagination.results` `0`, `pagination.pages` `0` and `more_pages` `false`.
4. **AC-004**: **Given** any search, **When** it is sent twice, including across a service restart and on different calendar days, **Then** both responses are identical, and results are ordered by ascending `deleted_on`, then ascending `personal_code` (FR-012).
5. **AC-005**: **Given** any record in a response, **Then** it carries exactly the four `DeletedResponse` fields with the types in Records, in the order `personal_code`, `deleted`, `deleted_on`, `last_updated`; `deleted` is `true`, and `last_updated` is on or after `deleted_on`.

---

### User Story 2 - Integrator Pages Through Deleted Records (Priority: P1)

An integrator walks every page of a deleted search, using the pagination block to know how many pages there are and when to stop.

**Why this priority**: The search is paginated by contract; a client that can't page sees only the first page.

**Independent Test**: Walk every page at several page sizes and check that each record appears exactly once and that the pagination block is right on every page.

**Acceptance Scenarios**:

1. **AC-006**: **Given** valid authentication, **When** `page` and `per_page` are omitted, **Then** `pagination.current_page` is `1`, `pagination.results_per_page` is `50`, `pages` is `1`, `more_pages` is `false`, and `results` holds every matching record.
2. **AC-007**: **Given** a search matching N records and a `per_page` of P, **When** the caller requests every page from 1 to `pagination.pages`, **Then** `pages` is ⌈N ÷ P⌉, every page but the last holds P records and the last holds the rest, `more_pages` is `true` on every page but the last, and the union of all pages is the N records, each exactly once, in the order of FR-012.
3. **AC-008**: **Given** valid authentication, **When** `page` is past the last page, **Then** the response is `200 OK` with `"results": []`, `current_page` equal to the requested page, `more_pages` `false`, and `results`, `pages` and `results_per_page` as for any other page of that search.
4. **AC-009**: **Given** valid authentication, **When** `per_page` is larger than the number of matching records, **Then** every match is on page 1, `pages` is `1` and `more_pages` is `false`.

---

### User Story 3 - Deleted People Agree With Office Holders and Leavers (Priority: P1)

An integrator who syncs current office holders, leavers and deleted records never finds two different people sharing a `personal_code` across the three.

**Why this priority**: Constitution Principle IV requires coherent synthetic data, and 013's DF-11 makes this feature responsible for it.

**Independent Test**: Compare every deleted record's `personal_code` with every office holder's and every leaver's in the default datasets.

**Acceptance Scenarios**:

1. **AC-010**: **Given** the default datasets, **Then** no deleted record's `personal_code` equals any current office holder's or any leaver's `personal_code`.
2. **AC-011**: **Given** valid authentication, **When** every People search page and every leavers search page is walked, **Then** no returned office holder or leaver has the `personal_code` of a deleted record.

---

### User Story 4 - Invalid Requests Are Rejected (Priority: P2)

An integrator who sends a malformed or incomplete request gets a clear `400`, never a silently wrong answer.

**Why this priority**: Principle VI forbids accepting and ignoring parameters; rejecting bad input is what exposes client bugs.

**Independent Test**: Send each invalid case in the Error Scenario Summary and check the status and fixed message.

**Acceptance Scenarios**:

1. **AC-012**: **Given** valid authentication, **When** a search omits `deleted_since` or gives it an empty or malformed value, including a date-time or a non-existent date (FR-010), **Then** the response is `400 Bad Request` with the fixed message for that case.
2. **AC-013**: **Given** valid authentication, **When** `page` or `per_page` is zero, negative, fractional, non-numeric, empty or larger than the largest 64-bit integer, **Then** the response is `400 Bad Request` naming that parameter.
3. **AC-014**: **Given** valid authentication, **When** a request carries a query parameter the route doesn't define (e.g. `foo=1`, People's `updated_since` or `include_previous_appointments`, or the leavers route's `left_since`), or repeats one, **Then** the response is `400 Bad Request` and no data is returned.
4. **AC-015**: **Given** valid authentication, **When** the path has a trailing slash or an extra segment (`/api/v1/deleted/`, `/api/v1/deleted/x`), **Then** the response is `404 Not Found` with "Resource not found.", as for every route.
5. **AC-016**: **Given** valid authentication, **When** the method isn't `GET`, or the `Accept` header excludes `application/json`, **Then** the response is `405` or `406` respectively, in the shared error shape.

---

### User Story 5 - Requests Without Valid Credentials Are Refused (Priority: P1)

An integrator without a valid bearer token gets `401` and no deleted-record data.

**Why this priority**: The route serves person records; it must be protected exactly like People, leavers and reference data.

**Independent Test**: Call the route with no token and with a wrong token.

**Acceptance Scenarios**:

1. **AC-017**: **Given** no `Authorization` header, or a token outside the configured set, **When** the route is called, **Then** the response is `401 Unauthorized` with "Unauthorized. Invalid or missing token.", the `WWW-Authenticate: Bearer` header and no deleted-record data.
2. **AC-018**: **Given** an invalid token and an otherwise invalid request (missing `deleted_since`, an unknown parameter), **Then** the response is still `401`: authentication is checked first (FR-003).

---

### User Story 6 - The Service Refuses a Broken Deleted Dataset (Priority: P2)

A maintainer who points the service at a different deleted fixture, or edits the default one, learns at start-up, not from a client, if it is broken.

**Why this priority**: The fixture can be swapped by configuration (Principle X); a broken one must never reach a request, as for People and leavers.

**Independent Test**: Start the service against fixtures that each break one rule, and against an empty fixture.

**Acceptance Scenarios**:

1. **AC-019**: **Given** a configured deleted fixture that breaks any rule of FR-036, including one whose record shares a `personal_code` with an office holder in the configured People dataset or a leaver in the configured leavers dataset, **When** the service starts, **Then** it refuses to start, and the failure message names the rule and the offending record's `personal_code` (or its position when the `personal_code` is missing or invalid).
2. **AC-020**: **Given** a configured deleted fixture holding `[]`, **When** the service starts, **Then** it starts, and every search returns `200` with no results, `pages` `0` and `more_pages` `false` (EC-006).

---

### User Story 7 - Existing Behaviour Is Unchanged (Priority: P2)

Everything the mock served before this feature behaves exactly as before.

**Why this priority**: Consumers already depend on the People, leavers, reference-data and operational endpoints.

**Independent Test**: Run every earlier feature's acceptance scenarios and golden-response tests.

**Acceptance Scenarios**:

1. **AC-021**: **Given** the delivered feature, **When** 002's to 017's acceptance scenarios are run, **Then** they all pass and every existing golden response is byte-for-byte identical.
2. **AC-022**: **Given** the delivered feature, **Then** the type-specific-code guard passes unchanged: no deleted-route source file names a reference-data type, and the reviewed People exception's file list is unchanged.

---

### User Story 8 - Documentation and Example Requests Cover the New Route (Priority: P3)

An integrator explores the deleted route through Swagger UI or the Postman collection without reading source code.

**Why this priority**: Required by Principles XVII and XVIII, but it follows from the route working.

**Independent Test**: Open the generated OpenAPI document and run the Postman collection against a running instance.

**Acceptance Scenarios**:

1. **AC-023**: **Given** a running instance, **When** the OpenAPI document is fetched, **Then** the deleted route appears under the "People" tag with every parameter, response status, schema, required flag and type of this spec, and contract tests confirm the document matches actual responses.
2. **AC-024**: **Given** a running instance and the example request collection with its environment, **When** the collection is run, **Then** a "Deleted" folder exercises a search with defaults, a paged search, a past-the-last page, a filtered search, a search matching nothing, each validation error class, an unknown and a repeated parameter, and missing and invalid credentials, each with checks for status, structure and key values, and no hard-coded environment values.

### Edge Cases

- **EC-001 — `deleted_since` on a record's own date**: A record whose `deleted_on` equals `deleted_since` is included (FR-011).
- **EC-002 — Ties on `deleted_on`**: Records deleted on the same date are ordered by `personal_code`, so page boundaries are stable.
- **EC-003 — Very large `page` or `per_page`**: Any positive whole number up to 9,223,372,036,854,775,807 is accepted, including values far beyond the dataset; a `page` past the last returns an empty page (AC-008), and a huge `per_page` puts every match on page 1 (AC-009). Neither returns `400` or `500`.
- **EC-004 — Leading zeros**: `page=007` means page 7, as for People and leavers.
- **EC-005 — `deleted_since` with a time**: A date-time such as `2025-06-01T00:00:00Z` is rejected with `400` "deleted_since must be a valid date."; only `YYYY-MM-DD` is accepted (FR-010).
- **EC-006 — Empty deleted fixture**: A configured fixture holding `[]` is valid; every search returns `200` with `"results": []`, `results` `0` and `pages` `0`.
- **EC-007 — `last_updated` after `deleted_on`**: `last_updated` may equal `deleted_on` (the record last changed when it was deleted) or be later (changed afterwards); it is never earlier (FR-033). `deleted_since` filters on `deleted_on` only, never on `last_updated`.
- **EC-008 — Other routes' parameters**: `updated_since`, `include_previous_appointments` and `left_since` are not defined on the deleted route and return `400` "Unsupported query parameter." (FR-015).
- **EC-009 — Order of checks**: authentication (`401`); route, method and media type (`404`/`405`/`406`); unknown or repeated query parameters (`400`); parameter values (`400`), `deleted_since` first, then `page`, then `per_page`. The first failure decides the response. As on the People and leavers routes, the operation declares that it produces `application/json`, so an `Accept` header that excludes it fails while the route is matched, before any parameter is checked: `Accept: text/plain` with no `deleted_since` returns `406`.
- **EC-010 — Unexpected failure**: An invalid fixture never reaches a request, because the service refuses to start (FR-036); any other unexpected fault returns `500` in the shared error shape, exposing no internal detail.
- **EC-011 — `personal_code` compared as written**: `personal_code` is a string. Uniqueness, the clash check with office holders and leavers, and the tie-break order all compare it exactly as written (character by character), never as a number. The default dataset gives every code the same number of digits and no leading zero, so text and numeric order agree there.

## Requirements *(mandatory)*

### Functional Requirements

**Routing, authentication and errors**

- **FR-001**: System MUST expose `GET /api/v1/deleted`, returning the deleted records that match `deleted_since`, one page at a time.
- **FR-002**: The route MUST appear under the contract's "People" tag in the generated API documentation, beside the People and leavers routes.
- **FR-003**: The route MUST require the existing bearer-token authentication, evaluated before any other check (EC-009), and MUST be read-only.
- **FR-004**: The route MUST carry the existing correlation-ID behaviour (`X-Correlation-Id` echoed on every response and equal to `traceId` on errors), and every error MUST use the shared `ErrorResponse` shape with the fixed messages of the Error Scenario Summary, never echoing caller input.
- **FR-005**: Paths MUST match exactly; a trailing slash or extra segment MUST return `404` "Resource not found.". Methods other than `GET` MUST return `405`, and an `Accept` header that excludes `application/json` MUST return `406`, as for every route.

**Query parameters**

- **FR-010**: `deleted_since` MUST be present and non-empty, and MUST be a real calendar date written exactly as `YYYY-MM-DD`, exactly as 013's FR-010 requires of `updated_since` and 017's FR-010 of `left_since`; a missing or empty value MUST return `400` "deleted_since is required.", and a date-time or any other time part, any other layout, a non-ASCII digit or a non-existent date (e.g. `2025-02-30`) MUST return `400` "deleted_since must be a valid date.".
- **FR-011**: The search MUST return exactly the records whose `deleted_on` is on or after `deleted_since`.
- **FR-012**: Results MUST be ordered by ascending `deleted_on`, then ascending `personal_code` (EC-011), before paging.
- **FR-013**: `page` MUST default to `1` and `per_page` to `50`, with exactly 013's FR-013 rules: when present, each MUST be a positive whole number written in decimal digits (leading zeros allowed), up to 9,223,372,036,854,775,807; zero, a sign, a fraction, letters, whitespace, an empty value or a larger number MUST return `400`. There is no other upper limit (EC-003).
- **FR-014**: Results MUST NOT depend on the system clock or the date the request is made (Principle V): the same request MUST return the same response every day and across restarts.
- **FR-015**: A query parameter that the route doesn't define MUST return `400`. Only `deleted_since`, `page` and `per_page` are defined.
- **FR-016**: A query parameter given more than once MUST return `400`, whatever its values.

**Pagination and reuse**

- **FR-017**: A response MUST be `{ "results": [...], "pagination": {...} }`, with `pagination` exactly as 013's FR-017 defines it: `results` (the number of matching records across all pages), `pages` (⌈`results` ÷ `results_per_page`⌉, `0` when nothing matches), `current_page` (the requested page), `results_per_page` (the effective `per_page`) and `more_pages` (`true` exactly when `current_page` < `pages`).
- **FR-018**: A `page` past the last page MUST return `200` with `"results": []` and the pagination block of FR-017.
- **FR-020**: Pagination, query-parameter parsing and messages, the undefined-and-repeated-parameter check, strict fixture reading and the fixture-shape checks MUST reuse the components 013 and 017 built, unchanged in behaviour for the People and leavers routes (Principle III; closes DF-11). Anything specific to deleted records (their record, their filter, their fixture rules) MUST NOT be added to those shared components.

**Response content**

- **FR-021**: Each record MUST carry exactly the four `DeletedResponse` fields, in the order `personal_code`, `deleted`, `deleted_on`, `last_updated`, with the types in Records and no field `null`. No other field may appear; in particular no `id` or `per_id`.

**Synthetic data**

- **FR-030**: The deleted dataset MUST be synthetic, deterministic and supplied by a checked-in fixture whose location is externally configurable (Principles IV, V and X). No deleted-records extract exists and none may be used.
- **FR-031**: The default dataset MUST contain 40 deleted records, so the default page size returns them all on one page and smaller page sizes exercise paging.
- **FR-032**: `personal_code` values MUST be unique, non-empty strings of ASCII digits, stable across releases of the default dataset. In the default dataset they MUST all have the same number of digits, none starting with `0`, in a range of their own that meets neither the office holders' nor the leavers' codes.
- **FR-033**: Every `deleted` MUST be `true`; `deleted_on` and `last_updated` MUST be real calendar dates, and `last_updated` MUST be on or after `deleted_on`.
- **FR-034**: No deleted record's `personal_code` may equal any current office holder's or any leaver's `personal_code`: deleted people, leavers and current office holders are different people (DF-11).
- **FR-035**: In the default dataset every `deleted_on` MUST be on or before the People reference date (013's FR-020, default `2026-01-01`); `last_updated` may be later. The default dataset MUST include: `deleted_on` values spread over at least 5 calendar years before that date and covering every month of the year (January to December) at least once; at least two records sharing a `deleted_on` (EC-002); records whose `last_updated` equals their `deleted_on` and records whose `last_updated` is later. An automated build test MUST check these rules, FR-031, FR-032's default-dataset rules and FR-034 against the default datasets.
- **FR-036**: At start-up the service MUST validate the configured deleted fixture, whatever its location, against FR-021's fields and types, FR-032's format and uniqueness rules, FR-033 and FR-034, checking FR-034 against the configured People and leavers datasets, and MUST refuse to start if any check fails. The failure message MUST name the first failing rule and the offending record's `personal_code` (or position when the `personal_code` is missing or invalid). An empty fixture is valid. The coverage rules of FR-031 and FR-035 and the default-dataset rules of FR-032 describe the default dataset and are checked only by the build test.
- **FR-037**: The People and leavers datasets and their start-up checks MUST be unchanged: the clash check is made only when deleted records are loaded.

**Unchanged behaviour and guard**

- **FR-050**: Every existing route and response, including the People and leavers routes, reference data and the operational endpoints, MUST be byte-for-byte unchanged (AC-021).
- **FR-051**: Deleted records carry no reference-data fields: the deleted route, its data and its code MUST NOT refer to any reference-data type, so the type-specific-code guard passes with no new exception (AC-022).

**Documentation and examples**

- **FR-053**: The route MUST appear in the generated OpenAPI document with every parameter, status code, schema, type, format and required flag of this spec, and contract tests MUST check the document against actual responses (Principle XVIII).
- **FR-054**: The example request collection MUST gain a "Deleted" folder as AC-024 describes, using environment variables for every environment-specific value, with a `deletedMidDate` variable (a `deleted_on` that splits the default dataset into two halves) in every environment (Principle XVII).
- **FR-055**: README and CLAUDE.md MUST describe the deleted route, its parameters, the dataset and its rules, record D-11, and record DF-11 as closed.
- **FR-056**: The deployed-copy smoke checks MUST include a deleted search, so a deployed copy is checked to serve it.

### Records

Types are inferred (Behavioural Reference) and match 013's and 017's for the same field names. Every field is required by the Swagger and always written; none is nullable.

**`DeletedResponse`**

| Field | Type | Notes |
|-------|------|-------|
| `personal_code` | string | Digits; the record's only identifier |
| `deleted` | boolean | Always `true` |
| `deleted_on` | string (date) | `YYYY-MM-DD`; filtered by `deleted_since` |
| `last_updated` | string (date) | `YYYY-MM-DD`; on or after `deleted_on` |

**`DeletedApiResponse`**: `results` (array of `DeletedResponse`) and `pagination` (`PaginationResponse`), both required.

**`PaginationResponse`**: 013's, unchanged: `results`, `pages`, `current_page`, `results_per_page` (integers), `more_pages` (boolean), all required.

### Error Scenario Summary

| Scenario | Example request | Expected result |
|----------|-----------------|-----------------|
| Search with defaults | `GET /api/v1/deleted?deleted_since=2000-01-01` | `200`, all 40 records on page 1, `more_pages` `false` |
| Paged search | `...&per_page=15&page=3` | `200`, the last 10 records, `pages` `3`, `more_pages` `false` |
| Past the last page | `...&page=2` | `200`, `"results": []` |
| No matches | `?deleted_since=2999-01-01` | `200`, `"results": []`, `pages` `0` |
| Missing `deleted_since` | `GET /api/v1/deleted` | `400`, "deleted_since is required." |
| Empty `deleted_since` | `?deleted_since=` | `400`, "deleted_since is required." |
| Malformed `deleted_since` | `?deleted_since=yesterday` | `400`, "deleted_since must be a valid date." |
| `deleted_since` with a time | `?deleted_since=2025-06-01T00:00:00Z` | `400`, "deleted_since must be a valid date." |
| Non-existent date | `?deleted_since=2025-02-30` | `400`, "deleted_since must be a valid date." |
| Bad `page` | `?deleted_since=2000-01-01&page=0` | `400`, "page must be a positive whole number." |
| Bad `per_page` | `?deleted_since=2000-01-01&per_page=abc` | `400`, "per_page must be a positive whole number." |
| Unknown query parameter | `?deleted_since=2000-01-01&foo=1` | `400`, "Unsupported query parameter." |
| Another route's parameter | `?deleted_since=2000-01-01&left_since=2000-01-01` | `400`, "Unsupported query parameter." |
| Repeated query parameter | `?deleted_since=2000-01-01&page=1&page=2` | `400`, "Query parameters must not be repeated." |
| Trailing slash | `GET /api/v1/deleted/` | `404`, "Resource not found." |
| Missing or invalid token | the route | `401`, "Unauthorized. Invalid or missing token." |
| Unsupported method | `POST /api/v1/deleted` | `405`, "Method not allowed." |
| Unacceptable media type | `Accept: text/plain` | `406`, "Not acceptable." |
| Unexpected failure | unexpected runtime fault | `500`, "Internal server error." |

### Key Entities

- **Deleted record**: One synthetic judicial office holder whose record has been deleted, identified only by `personal_code`, with the date it was deleted (`deleted_on`) and the date it last changed (`last_updated`). Never one of the current office holders or leavers.
- **Page**: One slice of a search's ordered matches, described by the pagination block; the same shape and component as the People and leavers searches.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of the 24 acceptance scenarios (AC-001 to AC-024) pass as automated tests.
- **SC-002**: Walking every page of a search at page sizes 1, 7, 15, 40 and 50 returns each matching record exactly once, in the same order, in 100% of runs.
- **SC-003**: 100 consecutive identical requests, including across a service restart and on different calendar days, return identical responses.
- **SC-004**: 0 deleted records share a `personal_code` with a current office holder or a leaver.
- **SC-005**: 0 requests without valid credentials receive deleted-record data; 100% receive `401`.
- **SC-006**: 0 invalid parameter values in the Error Scenario Summary are accepted; 100% return `400` with the documented message.
- **SC-007**: An integrator using the published API documentation and the example requests can retrieve every record deleted since a date on their first attempt, without reading source code.
- **SC-008**: Every earlier feature's golden response is byte-for-byte unchanged.
- **SC-009**: A deleted search with defaults (the whole default dataset on one page) meets 002's smoke-suite latency targets unchanged (p95 under 1 second by default, under 100 ms in strict mode), with every call returning `200`.

## Assumptions

- **Base path**: The mock serves the contract's `/api/v5` routes under its own `/api/v1`, as 013 and 017 recorded; the user's description gives `/api/v1/deleted`.
- **Inferred types**: The Swagger states no types. From its example: `personal_code` a string of digits, `deleted` a boolean, `deleted_on` and `last_updated` date-only strings, matching 013's and 017's types for the same names.
- **No `id` or `per_id`**: The `DeletedResponse` schema lists only four fields, so none is added; `personal_code` is the only identifier, and it orders ties, identifies records in start-up failures and is the only field checked for clashes.
- **`personal_code` is text** (Clarifications, EC-011): Personal codes are strings in every E-Links schema, so they are compared as written. Treating `"07100001"` and `"7100001"` as the same code would be a numeric reading the contract doesn't give; the default dataset avoids the question by using equal-length codes with no leading zero.
- **`deleted_since` is inclusive**: "deleted since this date" is read as on or after it, as 013 reads `updated_since` and 017 `left_since`.
- **`deleted_since` filters on `deleted_on`**: The parameter's description is about when people were deleted, so `last_updated` plays no part in the filter (EC-007).
- **Search order**: The Swagger states none; ascending `deleted_on`, then `personal_code`, gives a client the earliest deletions first and stable page boundaries, as 017's order does for `left_on`.
- **Deleted people are separate people** (Clarifications): Nobody is both a deleted record and a current office holder or leaver, so no `personal_code` is shared (FR-034), as 017 decided for leavers. A real E-Links deletion might remove a former office holder, but a mock that showed the same person as current and deleted would confuse an integrator's sync; 013's and 017's fixtures are not changed.
- **The clash check runs at start-up too**: Because any of the three fixtures can be replaced by configuration, FR-034 is checked against the configured People and leavers datasets at start-up as well as by the build test, as 017 does for leavers.
- **The reference date bounds the default data, not requests**: Every default `deleted_on` is on or before 013's reference date (FR-035), which only the build test checks; the route never compares dates with it, so a swapped-in fixture may hold later dates (as the Swagger's own example does), and filtering depends only on `deleted_since` (FR-011, FR-014).
- **Error statuses**: Statuses the Swagger omits follow the project's shared error contract (D-11), as for People (D-7) and leavers (D-10). There is no path identifier, so there is no `404` for an unknown record.
- **`results_per_page`** is the effective page size requested (or the default), as for People and leavers; the Swagger's pagination example is illustrative.
- **Dataset size** (Clarifications): 40 records is the user's figure. It fits on one default page, so default-page behaviour and multi-page behaviour are both exercised (the latter with smaller `per_page` values); the fixture can be swapped by configuration (Principle X).
- **No extract**: Nothing in the deleted dataset comes from a local extract. The Swagger is read only for the contract and is never a build input.
