# Feature Specification: Leavers API

**Feature Branch**: `017-leavers-api`

**Created**: 2026-12-18

**Status**: Draft

**Input**: User description: "017 — Leavers API. Add GET /api/v1/leavers (E-Links contract: GET /api/v5/leavers, "Get leavers", People tag; see joh-elinks-api/swagger-ui-elinks-api-v5.pdf, local-only and gitignored, never a build input), serving synthetic judicial office holders who have left. This closes the leavers half of 013's DF-11; the deleted route (GET /api/v5/deleted) stays out of scope and DF-11 stays open for it. Contract (Swagger): query parameters left_since (required string, "Only return people that have left since this date"), per_page (number, default 50) and page (number, default 1). 200 "The found leavers": LeaverApiResponse { results: [LeaverResponse], pagination } where LeaverResponse has id, per_id, personal_code, leaver, left_on, last_updated (all required) and pagination is the shared PaginationResponse [...]. 401 "Unauthorized. Invalid or missing token." [...] Behaviour: left_since follows 013's updated_since rules exactly [...] and is inclusive [...]. Order by ascending left_on, then ascending id, before paging. page and per_page follow 013's rules [...]. Undefined or repeated query parameters return 400. Results never depend on the system clock (Principle V) [...]. Reuse, don't duplicate (Principle III) [...]. Statuses the Swagger doesn't document (400, 405, 406, 500) use the shared error contract, as 013's D-7 does for People; record that as a contract deviation for this route. Data: a checked-in, entirely synthetic fixture [...], about 60 leavers [...]. Coherent with 013's office holders (DF-11) [...]. Validate the fixture at start-up [...] and refuse to start naming the rule and the record [...]; an empty fixture is valid. [...] Tests and artefacts: unit, integration (including the OpenAPI contract [...]), functional acceptance scenarios over real HTTP, a smoke check, a fixture rules test, Postman requests [...], and README and CLAUDE.md updates. NoTypeSpecificCodeTest must still pass. No change to existing routes." (Full description: see the feature's `/speckit-specify` invocation; the elided parts are restated in the sections below.)

## Context

Feature `013` served the two People routes that return current office holders, and built the project's first paginated endpoint with reusable components: pagination, the query-parameter rules and the strict fixture reader. It deferred the other two routes under the Swagger's "People" tag as **DF-11**: leavers and deleted people, which "MUST reuse this feature's pagination component rather than building another, and draw leavers and deleted people from a dataset coherent with this one".

This feature serves the leavers route only: a paginated search for office holders who have left, filtered by the date they left. The deleted route stays out of scope, so DF-11 stays open for it.

That shapes the feature:

- **A small record, a familiar search** (FR-001 to FR-016). A leaver carries six fields. The search behaves exactly like 013's People search, with `left_since` in place of `updated_since`, filtering on `left_on`.
- **Nothing rebuilt** (FR-020). Paging, parameter checks, error responses, authentication and correlation IDs come from what 013 and earlier features built.
- **New data, entirely synthetic and coherent with 013** (FR-030 to FR-037). A checked-in fixture of 60 leavers, none of whom is one of 013's 120 current office holders, and none sharing an identifier with one.
- **The rest of the mock is unchanged** (FR-050). Every existing route and response behaves exactly as before.

Everything already established for business endpoints applies to the leavers route unchanged and is not restated here except where this feature tests it: bearer-token authentication, correlation IDs, the shared error response shape, exact path matching, `405`/`406` handling and the `500` fallback.

## Clarifications

### Session 2026-12-18

- Q: Are leavers separate people from the current office holders, or are some the same people? → A: Separate people: no leaver appears on the People routes, and no `id`, `per_id` or `personal_code` is shared; 013's fixture is unchanged (FR-034, AC-010, AC-011).
- Q: Is the leaver/office-holder identifier clash checked at start-up against whichever People dataset is configured, or only by the build test? → A: Both: start-up refuses to start on a clash with the configured People dataset, and the build test checks the default datasets (FR-036, AC-019).
- Q: Must every leaver's `left_on` fall on or before the People reference date (2026-01-01), or may some be later? → A: Every `left_on` in the default dataset is on or before the configured reference date, spread over at least 5 years before it; `last_updated` may be later. Checked by the build test only (FR-035).

## Behavioural Reference

The supplied E-Links Swagger (`swagger-ui-elinks-api-v5.pdf`, "People" section, `GET /api/v5/leavers` and the `LeaverResponse` and `LeaverApiResponse` schemas) defines the following. It gives no field types; the types below are inferred from its example and match 013's for the same fields (Records).

| Aspect | E-Links reference behaviour | This mock |
|--------|-----------------------------|-----------|
| Route | `GET /api/v5/leavers` ("Get leavers") | `GET /api/v1/leavers` (the project's base path, as for People and reference data) |
| Parameters | `left_since` (required string, "Only return people that have left since this date."), `per_page` (number, "Defaults to 50"), `page` (number, "Defaults to 1") | Same; validation rules in FR-010 to FR-016 |
| 200 body | `LeaverApiResponse`: `results` (array of `LeaverResponse`) and `pagination`, both required | Same |
| `LeaverResponse` | `id`, `per_id`, `personal_code`, `leaver`, `left_on`, `last_updated`, all required | Same, with the types in Records |
| `pagination` | `PaginationResponse`: `results`, `pages`, `current_page`, `results_per_page`, `more_pages` | Same, all required, shared with People |
| 401 | "Unauthorized. Invalid or missing token." | Same |
| Validation errors, unsupported method or media type, 5xx | **Not documented** | The project's shared error contract (D-10, Error Scenario Summary) |
| Deleted | `GET /api/v5/deleted` | Out of scope (DF-11 stays open) |

The Swagger's example gives every leaver the same `personal_code` ("1234567890") and the same dates; it is illustrative, and this mock's records are unique (FR-032).

### Contract Deviations

Per the constitution's Governance section, intentional deviations from the E-Links contract are recorded here:

| # | Deviation | Reason | Type |
|---|-----------|--------|------|
| D-10 | The leavers route returns `400`, `404`, `405`, `406` and `500` in the shared `ErrorResponse` shape for cases the Swagger doesn't document (Error Scenario Summary) | The Swagger documents only `200` and `401`. A mock that accepted invalid parameters would hide integration bugs (Principle VI); the shared shape is required by Principle IX. The same reasoning as 013's D-7 for the People routes. | Permanent, scope-justified; to be revisited if real E-Links error behaviour becomes known |

No other deviation applies. Field names, nesting and required flags follow the Swagger exactly; the inferred types are not deviations, since the Swagger states none.

### Deferred Items

| # | Item | Status after this feature |
|---|------|---------------------------|
| DF-11 | Leavers and deleted (013) | **Leavers closed** by this feature (FR-020, FR-034). **Deleted stays open**: the later feature MUST reuse the same pagination and query-parameter components and draw deleted people from a dataset coherent with both the office holders and the leavers. **Closed by 018** (`specs/018-deleted-api/`), so DF-11 is closed in full. |

## User Scenarios & Testing *(mandatory)*

The actors are the **integrator** (a team testing a client of the E-Links People API against this mock) and the **maintainer** (who owns this repository).

### User Story 1 - Integrator Finds People Who Have Left Since a Date (Priority: P1)

An integrator syncing office holders asks for everyone who has left since a date, so their client can mark those people as gone, and gets back only those leavers, in a stable order.

**Why this priority**: Finding leavers by date is the route's only purpose; without it the endpoint has no value.

**Independent Test**: Request the search with a `left_since` earlier than every record, and with one in the middle of the range, and check the counts, the order and that every returned leaver left on or after the date.

**Acceptance Scenarios**:

1. **AC-001**: **Given** valid authentication, **When** the caller sends `GET /api/v1/leavers?left_since=<a date before every record>`, **Then** the response is `200 OK`, `application/json`, with exactly two top-level fields, `results` and `pagination`; `results` holds the first 50 leavers and `pagination.results` equals the dataset size.
2. **AC-002**: **Given** valid authentication, **When** `left_since` is a date inside the dataset's range, **Then** only leavers whose `left_on` is on or after it are counted and returned, and `pagination.results` equals that count.
3. **AC-003**: **Given** valid authentication, **When** `left_since` is later than every `left_on`, **Then** the response is `200 OK` with `"results": []`, `pagination.results` `0`, `pagination.pages` `0` and `more_pages` `false`.
4. **AC-004**: **Given** any search, **When** it is sent twice, including across a service restart and on different calendar days, **Then** both responses are identical, and results are ordered by ascending `left_on`, then ascending `id` (FR-012).
5. **AC-005**: **Given** any leaver in a response, **Then** it carries exactly the six `LeaverResponse` fields with the types in Records, `leaver` is `true`, and `last_updated` is on or after `left_on`.

---

### User Story 2 - Integrator Pages Through Leavers (Priority: P1)

An integrator walks every page of a leavers search, using the pagination block to know how many pages there are and when to stop.

**Why this priority**: The search is paginated by contract; a client that can't page sees only the first 50 leavers.

**Independent Test**: Walk every page at several page sizes and check that each leaver appears exactly once and that the pagination block is right on every page.

**Acceptance Scenarios**:

1. **AC-006**: **Given** valid authentication, **When** `page` and `per_page` are omitted, **Then** `pagination.current_page` is `1`, `pagination.results_per_page` is `50`, and `results` holds the first 50 matching leavers.
2. **AC-007**: **Given** a search matching N leavers and a `per_page` of P, **When** the caller requests every page from 1 to `pagination.pages`, **Then** `pages` is ⌈N ÷ P⌉, every page but the last holds P leavers and the last holds the rest, `more_pages` is `true` on every page but the last, and the union of all pages is the N leavers, each exactly once, in the order of FR-012.
3. **AC-008**: **Given** valid authentication, **When** `page` is past the last page, **Then** the response is `200 OK` with `"results": []`, `current_page` equal to the requested page, `more_pages` `false`, and `results`, `pages` and `results_per_page` as for any other page of that search.
4. **AC-009**: **Given** valid authentication, **When** `per_page` is larger than the number of matching leavers, **Then** every match is on page 1, `pages` is `1` and `more_pages` is `false`.

---

### User Story 3 - Leavers Agree With the Current Office Holders (Priority: P1)

An integrator who syncs both current office holders and leavers never finds the same person in both, or two different people sharing an identifier.

**Why this priority**: Constitution Principle IV requires coherent synthetic data, and 013's DF-11 makes this feature responsible for it.

**Independent Test**: Compare every leaver's `id`, `per_id` and `personal_code` with every office holder's in the default datasets, and look each leaver up on the People route.

**Acceptance Scenarios**:

1. **AC-010**: **Given** the default datasets, **Then** no leaver's `id`, `per_id` or `personal_code` equals any current office holder's `id`, `per_id` or `personal_code` respectively.
2. **AC-011**: **Given** valid authentication and a leaver's `id`, **When** the caller sends `GET /api/v1/people/{id}`, **Then** the response is `404 Not Found`, and no People search returns that leaver.

---

### User Story 4 - Invalid Requests Are Rejected (Priority: P2)

An integrator who sends a malformed or incomplete request gets a clear `400`, never a silently wrong answer.

**Why this priority**: Principle VI forbids accepting and ignoring parameters; rejecting bad input is what exposes client bugs.

**Independent Test**: Send each invalid case in the Error Scenario Summary and check the status and fixed message.

**Acceptance Scenarios**:

1. **AC-012**: **Given** valid authentication, **When** a search omits `left_since` or gives it an empty or malformed value, including a date-time or a non-existent date (FR-010), **Then** the response is `400 Bad Request` with the fixed message for that case.
2. **AC-013**: **Given** valid authentication, **When** `page` or `per_page` is zero, negative, fractional, non-numeric, empty or larger than the largest 64-bit integer, **Then** the response is `400 Bad Request` naming that parameter.
3. **AC-014**: **Given** valid authentication, **When** a request carries a query parameter the route doesn't define (e.g. `foo=1`, `updated_since` or `include_previous_appointments`), or repeats one, **Then** the response is `400 Bad Request` and no data is returned.
4. **AC-015**: **Given** valid authentication, **When** the path has a trailing slash or an extra segment (`/api/v1/leavers/`, `/api/v1/leavers/x`), **Then** the response is `404 Not Found` with "Resource not found.", as for every route.
5. **AC-016**: **Given** valid authentication, **When** the method isn't `GET`, or the `Accept` header excludes `application/json`, **Then** the response is `405` or `406` respectively, in the shared error shape.

---

### User Story 5 - Requests Without Valid Credentials Are Refused (Priority: P1)

An integrator without a valid bearer token gets `401` and no leaver data.

**Why this priority**: The route serves person records; it must be protected exactly like People and reference data.

**Independent Test**: Call the route with no token and with a wrong token.

**Acceptance Scenarios**:

1. **AC-017**: **Given** no `Authorization` header, or a token outside the configured set, **When** the route is called, **Then** the response is `401 Unauthorized` with "Unauthorized. Invalid or missing token.", the `WWW-Authenticate: Bearer` header and no leaver data.
2. **AC-018**: **Given** an invalid token and an otherwise invalid request (missing `left_since`, an unknown parameter), **Then** the response is still `401`: authentication is checked first (FR-003).

---

### User Story 6 - The Service Refuses a Broken Leavers Dataset (Priority: P2)

A maintainer who points the service at a different leavers fixture, or edits the default one, learns at start-up, not from a client, if it is broken.

**Why this priority**: The fixture can be swapped by configuration (Principle X); a broken one must never reach a request, as for People.

**Independent Test**: Start the service against fixtures that each break one rule, and against an empty fixture.

**Acceptance Scenarios**:

1. **AC-019**: **Given** a configured leavers fixture that breaks any rule of FR-036, including one whose leaver shares an `id`, `per_id` or `personal_code` with an office holder in the configured People dataset, **When** the service starts, **Then** it refuses to start, and the failure message names the rule and the offending record's `id` (or its position when the `id` is missing or invalid).
2. **AC-020**: **Given** a configured leavers fixture holding `[]`, **When** the service starts, **Then** it starts, and every search returns `200` with no results, `pages` `0` and `more_pages` `false` (EC-006).

---

### User Story 7 - Existing Behaviour Is Unchanged (Priority: P2)

Everything the mock served before this feature behaves exactly as before.

**Why this priority**: Consumers already depend on the People, reference-data and operational endpoints.

**Independent Test**: Run every earlier feature's acceptance scenarios and golden-response tests.

**Acceptance Scenarios**:

1. **AC-021**: **Given** the delivered feature, **When** 002's to 016's acceptance scenarios are run, **Then** they all pass and every existing golden response is byte-for-byte identical.
2. **AC-022**: **Given** the delivered feature, **Then** the type-specific-code guard passes unchanged: no leavers source file names a reference-data type, and the reviewed People exception's file list is unchanged.

---

### User Story 8 - Documentation and Example Requests Cover the New Route (Priority: P3)

An integrator explores the leavers route through Swagger UI or the Postman collection without reading source code.

**Why this priority**: Required by Principles XVII and XVIII, but it follows from the route working.

**Independent Test**: Open the generated OpenAPI document and run the Postman collection against a running instance.

**Acceptance Scenarios**:

1. **AC-023**: **Given** a running instance, **When** the OpenAPI document is fetched, **Then** the leavers route appears under the "People" tag with every parameter, response status, schema, required flag and type of this spec, and contract tests confirm the document matches actual responses.
2. **AC-024**: **Given** a running instance and the example request collection with its environment, **When** the collection is run, **Then** a "Leavers" folder exercises a search with defaults, a later page, a past-the-last page, a filtered search, a search matching nothing, each validation error class, an unknown and a repeated parameter, and missing and invalid credentials, each with checks for status, structure and key values, and no hard-coded environment values.

### Edge Cases

- **EC-001 — `left_since` on a leaver's own date**: A leaver whose `left_on` equals `left_since` is included (FR-011).
- **EC-002 — Ties on `left_on`**: Leavers who left on the same date are ordered by `id`, so page boundaries are stable.
- **EC-003 — Very large `page` or `per_page`**: Any positive whole number up to 9,223,372,036,854,775,807 is accepted, including values far beyond the dataset; a `page` past the last returns an empty page (AC-008), and a huge `per_page` puts every match on page 1 (AC-009). Neither returns `400` or `500`.
- **EC-004 — Leading zeros**: `page=007` means page 7, as for People.
- **EC-005 — `left_since` with a time**: A date-time such as `2025-06-01T00:00:00Z` is rejected with `400` "left_since must be a valid date."; only `YYYY-MM-DD` is accepted (FR-010).
- **EC-006 — Empty leavers fixture**: A configured fixture holding `[]` is valid; every search returns `200` with `"results": []`, `results` `0` and `pages` `0`.
- **EC-007 — `last_updated` after `left_on`**: `last_updated` may equal `left_on` (the record last changed when the person left) or be later (corrected afterwards); it is never earlier (FR-033). `left_since` filters on `left_on` only, never on `last_updated`.
- **EC-008 — People-route parameters**: `updated_since` and `include_previous_appointments` are not defined on the leavers route and return `400` "Unsupported query parameter." (FR-015).
- **EC-009 — Order of checks**: authentication (`401`); route, method and media type (`404`/`405`/`406`); unknown or repeated query parameters (`400`); parameter values (`400`), `left_since` first, then `page`, then `per_page`. The first failure decides the response. As on the People routes, the operation declares that it produces `application/json`, so an `Accept` header that excludes it fails while the route is matched, before any parameter is checked: `Accept: text/plain` with no `left_since` returns `406`.
- **EC-010 — Unexpected failure**: An invalid fixture never reaches a request, because the service refuses to start (FR-036); any other unexpected fault returns `500` in the shared error shape, exposing no internal detail.

## Requirements *(mandatory)*

### Functional Requirements

**Routing, authentication and errors**

- **FR-001**: System MUST expose `GET /api/v1/leavers`, returning the leavers that match `left_since`, one page at a time.
- **FR-002**: The route MUST appear under the contract's "People" tag in the generated API documentation, beside the People routes.
- **FR-003**: The route MUST require the existing bearer-token authentication, evaluated before any other check (EC-009), and MUST be read-only.
- **FR-004**: The route MUST carry the existing correlation-ID behaviour (`X-Correlation-Id` echoed on every response and equal to `traceId` on errors), and every error MUST use the shared `ErrorResponse` shape with the fixed messages of the Error Scenario Summary, never echoing caller input.
- **FR-005**: Paths MUST match exactly; a trailing slash or extra segment MUST return `404` "Resource not found.". Methods other than `GET` MUST return `405`, and an `Accept` header that excludes `application/json` MUST return `406`, as for every route.

**Query parameters**

- **FR-010**: `left_since` MUST be present and non-empty, and MUST be a real calendar date written exactly as `YYYY-MM-DD`, exactly as 013's FR-010 requires of `updated_since`; a missing or empty value, a date-time or any other time part, any other layout, or a non-existent date (e.g. `2025-02-30`) MUST return `400`.
- **FR-011**: The search MUST return exactly the leavers whose `left_on` is on or after `left_since`.
- **FR-012**: Results MUST be ordered by ascending `left_on`, then ascending `id`, before paging.
- **FR-013**: `page` MUST default to `1` and `per_page` to `50`, with exactly 013's FR-013 rules: when present, each MUST be a positive whole number written in decimal digits (leading zeros allowed), up to 9,223,372,036,854,775,807; zero, a sign, a fraction, letters, whitespace, an empty value or a larger number MUST return `400`. There is no other upper limit (EC-003).
- **FR-014**: Results MUST NOT depend on the system clock or the date the request is made (Principle V): the same request MUST return the same response every day and across restarts.
- **FR-015**: A query parameter that the route doesn't define MUST return `400`. Only `left_since`, `page` and `per_page` are defined.
- **FR-016**: A query parameter given more than once MUST return `400`, whatever its values.

**Pagination and reuse**

- **FR-017**: A response MUST be `{ "results": [...], "pagination": {...} }`, with `pagination` exactly as 013's FR-017 defines it: `results` (the number of matching leavers across all pages), `pages` (⌈`results` ÷ `results_per_page`⌉, `0` when nothing matches), `current_page` (the requested page), `results_per_page` (the effective `per_page`) and `more_pages` (`true` exactly when `current_page` < `pages`).
- **FR-018**: A `page` past the last page MUST return `200` with `"results": []` and the pagination block of FR-017.
- **FR-020**: Pagination, query-parameter parsing and messages, the undefined-and-repeated-parameter check and strict fixture reading MUST reuse the components 013 built for People, unchanged in behaviour for the People routes (Principle III; closes the leavers half of DF-11). Anything specific to leavers (their record, their filter, their fixture rules) MUST NOT be added to those shared components.

**Response content**

- **FR-021**: Each leaver MUST carry exactly the six `LeaverResponse` fields, with the types in Records and no field `null`. No other field may appear.

**Synthetic data**

- **FR-030**: The leavers dataset MUST be synthetic, deterministic and supplied by a checked-in fixture whose location is externally configurable (Principles IV, V and X). No leavers extract exists and none may be used.
- **FR-031**: The default dataset MUST contain 60 leavers, so the default page size gives two pages, the second holding 10.
- **FR-032**: `id` values MUST be unique lower-case UUIDs; `per_id` values unique positive integers; `personal_code` values unique non-empty strings of digits. All MUST be stable across releases of the default dataset.
- **FR-033**: Every `leaver` MUST be `true`; `left_on` and `last_updated` MUST be real calendar dates, and `last_updated` MUST be on or after `left_on`.
- **FR-034**: No leaver's `id`, `per_id` or `personal_code` may equal any current office holder's `id`, `per_id` or `personal_code` respectively: leavers and current office holders are different people (DF-11).
- **FR-035**: In the default dataset every `left_on` MUST be on or before the People reference date (013's FR-020, default `2026-01-01`), so every leaver had left by the date on which every current office holder is still in post; `last_updated` may be later. The default dataset MUST include: `left_on` values spread over at least 5 calendar years before that date and covering every month of the year (January to December) at least once; at least two leavers sharing a `left_on` (EC-002); leavers whose `last_updated` equals their `left_on` and leavers whose `last_updated` is later. An automated build test MUST check these rules, FR-031 and FR-034 against the default datasets.
- **FR-036**: At start-up the service MUST validate the configured leavers fixture, whatever its location, against FR-021's fields and types, FR-032's format and uniqueness rules, FR-033 and FR-034, checking FR-034 against the configured People dataset, and MUST refuse to start if any check fails. The failure message MUST name the first failing rule and the offending record's `id` (or position when the `id` is missing or invalid). An empty fixture is valid. The coverage rules of FR-031 and FR-035 describe the default dataset and are checked only by the build test.

**Unchanged behaviour and guard**

- **FR-050**: Every existing route and response, including the People routes, reference data and the operational endpoints, MUST be byte-for-byte unchanged (AC-021).
- **FR-051**: Leavers carry no reference-data fields: the leavers route, its data and its code MUST NOT refer to any reference-data type, so the type-specific-code guard passes with no new exception (AC-022).

**Documentation and examples**

- **FR-053**: The route MUST appear in the generated OpenAPI document with every parameter, status code, schema, type, format and required flag of this spec, and contract tests MUST check the document against actual responses (Principle XVIII).
- **FR-054**: The example request collection MUST gain a "Leavers" folder as AC-024 describes, using environment variables for every environment-specific value (Principle XVII).
- **FR-055**: README and CLAUDE.md MUST describe the leavers route, its parameters, the dataset and its rules, record D-10, and record DF-11 as closed for leavers and still open for deleted.
- **FR-056**: The deployed-copy smoke checks MUST include a leavers search, so a deployed copy is checked to serve it.

### Records

Types are inferred (Behavioural Reference) and match 013's for the same field names. Every field is required by the Swagger and always written; none is nullable.

**`LeaverResponse`**

| Field | Type | Notes |
|-------|------|-------|
| `id` | string (uuid) | Lower case |
| `per_id` | integer | |
| `personal_code` | string | Digits |
| `leaver` | boolean | Always `true` |
| `left_on` | string (date) | `YYYY-MM-DD`; filtered by `left_since` |
| `last_updated` | string (date) | `YYYY-MM-DD`; on or after `left_on` |

**`LeaverApiResponse`**: `results` (array of `LeaverResponse`) and `pagination` (`PaginationResponse`), both required.

**`PaginationResponse`**: 013's, unchanged: `results`, `pages`, `current_page`, `results_per_page` (integers), `more_pages` (boolean), all required.

### Error Scenario Summary

| Scenario | Example request | Expected result |
|----------|-----------------|-----------------|
| Search with defaults | `GET /api/v1/leavers?left_since=2000-01-01` | `200`, first 50 leavers, pagination |
| Later page | `...&page=2` | `200`, the last 10 leavers, `more_pages` `false` |
| Past the last page | `...&page=3` | `200`, `"results": []` |
| No matches | `?left_since=2999-01-01` | `200`, `"results": []`, `pages` `0` |
| Missing `left_since` | `GET /api/v1/leavers` | `400`, "left_since is required." |
| Empty `left_since` | `?left_since=` | `400`, "left_since is required." |
| Malformed `left_since` | `?left_since=yesterday` | `400`, "left_since must be a valid date." |
| `left_since` with a time | `?left_since=2025-06-01T00:00:00Z` | `400`, "left_since must be a valid date." |
| Non-existent date | `?left_since=2025-02-30` | `400`, "left_since must be a valid date." |
| Bad `page` | `?left_since=2000-01-01&page=0` | `400`, "page must be a positive whole number." |
| Bad `per_page` | `?left_since=2000-01-01&per_page=abc` | `400`, "per_page must be a positive whole number." |
| Unknown query parameter | `?left_since=2000-01-01&foo=1` | `400`, "Unsupported query parameter." |
| Repeated query parameter | `?left_since=2000-01-01&page=1&page=2` | `400`, "Query parameters must not be repeated." |
| Trailing slash | `GET /api/v1/leavers/` | `404`, "Resource not found." |
| Missing or invalid token | the route | `401`, "Unauthorized. Invalid or missing token." |
| Unsupported method | `POST /api/v1/leavers` | `405`, "Method not allowed." |
| Unacceptable media type | `Accept: text/plain` | `406`, "Not acceptable." |
| Unexpected failure | unexpected runtime fault | `500`, "Internal server error." |

### Key Entities

- **Leaver**: One synthetic judicial office holder who has left, identified by a UUID `id`, with `per_id` and `personal_code` as secondary identifiers, the date they left (`left_on`) and the date their record last changed (`last_updated`). Never one of the current office holders.
- **Page**: One slice of a search's ordered matches, described by the pagination block; the same shape and component as the People search.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of the 24 acceptance scenarios (AC-001 to AC-024) pass as automated tests.
- **SC-002**: Walking every page of a search at page sizes 1, 7, 50 and 60 returns each matching leaver exactly once, in the same order, in 100% of runs.
- **SC-003**: 100 consecutive identical requests, including across a service restart and on different calendar days, return identical responses.
- **SC-004**: 0 leavers share an `id`, `per_id` or `personal_code` with a current office holder.
- **SC-005**: 0 requests without valid credentials receive leaver data; 100% receive `401`.
- **SC-006**: 0 invalid parameter values in the Error Scenario Summary are accepted; 100% return `400` with the documented message.
- **SC-007**: An integrator using the published API documentation and the example requests can retrieve every leaver since a date on their first attempt, without reading source code.
- **SC-008**: Every earlier feature's golden response is byte-for-byte unchanged.
- **SC-009**: Each of these requests meets 002's smoke-suite latency targets unchanged (p95 under 1 second by default, under 100 ms in strict mode), with every call returning `200`: a leavers search with defaults, and one returning the whole default dataset on one page (`per_page=60`).

## Assumptions

- **Base path**: The mock serves the contract's `/api/v5` routes under its own `/api/v1`, as 013 recorded for People; the user's description gives `/api/v1/leavers`. Changing the whole mock's version prefix is a separate, undecided question and not part of this feature.
- **Inferred types**: The Swagger states no types. From its example: `id` a UUID string, `per_id` an integer, `personal_code` a string of digits, `leaver` a boolean, `left_on` and `last_updated` date-only strings, matching 013's types for the same names.
- **`left_since` is inclusive**: "left since this date" is read as on or after it, as 013 reads `updated_since`.
- **`left_since` filters on `left_on`**: The parameter's description is about when people left, so `last_updated` plays no part in the filter (EC-007).
- **Search order**: The Swagger states none; ascending `left_on`, then `id`, gives a client the earliest leavers first and stable page boundaries, as 013's order does for `last_updated`.
- **Leavers are separate people** (Clarifications): Nobody is both a current office holder and a leaver, so leavers don't appear on the People routes and no identifier is shared (FR-034). 013's office holders all have `leaving_on` `null`, which agrees, and 013's fixture is not changed.
- **The clash check runs at start-up too** (Clarifications): Because either fixture can be replaced by configuration, FR-034 is checked against the configured People dataset at start-up as well as by the build test.
- **The reference date bounds the default data, not requests** (Clarifications): 013's configured reference date stands in for "today". Every default `left_on` is on or before it (FR-035), which only the build test checks; the route never compares dates with it, so a swapped-in fixture may hold later dates, and filtering depends only on `left_since` (FR-011, FR-014).
- **Error statuses**: Statuses the Swagger omits follow the project's shared error contract (D-10), as 013's D-7 does for People. Unlike People there is no path identifier, so there is no `404` for an unknown record.
- **`results_per_page`** is the effective page size requested (or the default), as for People; the Swagger's pagination examples are illustrative.
- **Dataset size**: 60 leavers is enough to exercise paging at the default size without slowing the build; the fixture can be swapped by configuration (Principle X).
- **No extract**: Nothing in the leavers dataset comes from a local extract. The Swagger is read only for the contract and is never a build input.
