# ctam-jomockapi

A mock implementation of the **E-Links API** (Ministry of Justice / judiciary.uk) — a
Java/Spring Boot service that stands in for the real E-Links API for integration testing
and development, serving synthetic data only.

## Purpose

The real E-Links API's Swagger/OpenAPI specification is the source of truth for this mock.
Every endpoint the mock exposes preserves the real API's paths, methods, parameters,
response shapes, status codes, filtering, and pagination behaviour, so consumers can
develop and test against it exactly as they would against the real service — without
touching production data.

Reference extracts from the real service are local-only reference material: they are
gitignored, never committed, and the build doesn't depend on them. The checked-in fixtures
are synthetic.

## Governance

This project is built following the principles in
[`.specify/memory/constitution.md`](.specify/memory/constitution.md) — contract-first
development, a component-centric Spring Boot architecture, synthetic data only,
deterministic behaviour, and centralised, reusable handling of pagination, filtering,
validation, and reference data. Any change to the mock's observable HTTP behaviour must
trace back to the source specification.

## Development process

This repository is developed feature-by-feature using the
[Spec Kit](https://github.com/github/spec-kit) workflow. Each feature lives under
`specs/<feature-name>/` with its specification, implementation plan, and task
breakdown.

## Status

Implemented and covered by automated tests:

- the HMCTS operational endpoints, unauthenticated and outside the E-Links contract: `GET /health`,
  `/health/liveness` and `/health/readiness` (`{"status":"UP"}`), which the Kubernetes probes use, `GET /info` (build
  and git details) and `GET /prometheus` (metrics). See [Operational endpoints](#operational-endpoints) and
  `specs/016-platform-info-metrics/`. The E-Links healthcheck `GET /api/v1/healthcheck` (001) was removed in 016
  (contract deviation D-9): these endpoints replace it
- the Reference Data API for all eleven E-Links types, from appointment titles to ticket category
  types (see [Reference data](#reference-data) and `specs/002-reference-data-api/` to
  `specs/012-ticket-category-types-reference-data/`)
- the People API's search and single office holder routes (see [People](#people) and
  `specs/013-people-api/`)
- the leavers search, for office holders who have left (see [Leavers](#leavers) and `specs/017-leavers-api/`)
- the deleted search, for office holders whose records have been deleted (see [Deleted](#deleted) and
  `specs/018-deleted-api/`), so every route under the E-Links "People" tag is served
- the HMCTS Jenkins pipeline, with each pull request deployed to preview and tested there, and `master` deployed to
  AAT with bearer tokens from Key Vault (see [Jenkins pipeline, preview and AAT](#jenkins-pipeline-preview-and-aat),
  `specs/014-jenkins-preview-deployment/` and `specs/015-aat-deployment-key-vault/`; the AAT rollout steps outside
  this repository are in that feature's `rollout-checklist.md`)

### Quality gates

```bash
./gradlew check                 # compile (-Werror), Checkstyle, the four test suites, JaCoCo + coverage gate, OWASP check
./gradlew check -PskipOwasp     # quicker local run without the NVD download (CI never skips it)
./gradlew dependencyUpdates     # dependency freshness report
```

The coverage report, merged from all four suites, is at `build/reports/jacoco/test/html/index.html`.
`check` fails if line coverage drops below 90% or branch coverage below 80%, and CI shows the figures
on each run's summary page. Run one suite at a time with
`./gradlew test`, `integrationTest`, `functionalTest` or `smokeTest`. The OWASP check reads an NVD
API key from `NVD_API_KEY`; without one it runs slowly, and in CI it fails rather than run keyless.

## Running locally

Prerequisites: none beyond the Gradle wrapper committed in this repo — it will
provision the required Java 25 toolchain automatically on first run.

```bash
./start.sh
```

This builds and runs the application in the foreground on `http://localhost:8080`
(stop it with `Ctrl+C`). It's a plain process — no IDE or Claude session required —
so it can be started independently and exercised by any HTTP client.

Once it's running, verify it directly:

```bash
curl -i http://localhost:8080/health
```

Or exercise it with the checked-in Postman collection (`postman/`), which has a request
with assertions for each success and error case:

```bash
npx newman run postman/ctam-jomockapi.postman_collection.json \
  -e postman/ctam-jomockapi.postman_environment.json
```

To run the same collection against a preview copy (HMCTS VPN needed), use
`postman/ctam-jomockapi.preview.postman_environment.json`. It holds the preview token (see
[Bearer tokens by environment](#bearer-tokens-by-environment)) and a `baseUrl` with a `<N>` placeholder, because each pull
request has its own copy. Give the pull request's number when you run it (the copy must still be running: label the
pull request `enable_keep_helm`):

```bash
npx newman run postman/ctam-jomockapi.postman_collection.json \
  -e postman/ctam-jomockapi.preview.postman_environment.json \
  --env-var baseUrl=https://ctam-jomockapi-pr-<N>.preview.platform.hmcts.net
```

There are environments for each deployed copy, all with the same variables. Besides `baseUrl` and the tokens, they hold
the same data values everywhere: `personId` (an office holder), `peopleMidDate` (a `last_updated` inside the People
data), `leaversMidDate` (`2022-09-08`, a `left_on` that splits the 60 leavers into two halves of 30) and
`deletedMidDate` (`2022-08-17`, a `deleted_on` that splits the 40 deleted records into two halves of 20).

| Environment file | `baseUrl` | `bearerToken` |
|---|---|---|
| `ctam-jomockapi.postman_environment.json` | `http://localhost:8080` | `local-dev-token` |
| `ctam-jomockapi.preview.postman_environment.json` | `https://ctam-jomockapi-pr-<N>.preview.platform.hmcts.net`: replace `<N>` | the preview token |
| `ctam-jomockapi.aat.postman_environment.json` | `http://ctam-jomockapi-aat.service.core-compute-aat.internal` | empty: pass it |
| `ctam-jomockapi.prod.postman_environment.json` | `http://ctam-jomockapi-prod.service.core-compute-prod.internal` (HMCTS naming; production isn't deployed yet, DF-13) | empty: pass it |

The AAT and prod tokens are in Key Vault (`ctam-aat`, `ctam-prod`) and are never committed, so pass them with
`--env-var bearerToken="$TOKEN"` (see [Checking an AAT copy](#checking-an-aat-copy)). Before each request the collection
checks that `baseUrl` is set and has no `<N>` placeholder, and that `bearerToken` isn't empty when the request needs
it. If not, the request fails with a message saying which value to pass, instead of a confusing `401` or address error.

Swagger UI is available at `http://localhost:8080/swagger-ui/index.html`, and the
raw OpenAPI document at `http://localhost:8080/v3/api-docs`.

## Operational endpoints

Served at the root, as in other HMCTS Spring Boot services, by Spring Boot Actuator with Micrometer's Prometheus
registry (016). None needs a token, none gets a correlation ID, and each accepts only `GET`. The full contract is in
`specs/016-platform-info-metrics/contracts/operational-endpoints.md`.

| Path | Answers |
|---|---|
| `/health` | `{"status":"UP"}`, or `503` with `OUT_OF_SERVICE` or `DOWN`. The Jenkins pipeline polls it after deploying. Before 016 it answered `{"status":"ok"}` |
| `/health/liveness` | `{"status":"UP"}`, or `503` `{"status":"DOWN"}` |
| `/health/readiness` | `{"status":"UP"}`, or `503` `{"status":"OUT_OF_SERVICE"}` while starting or refusing traffic |
| `/info` | `build` (name, artifact, group, version `0.0.1`, time) and `git` (branch, 7-character commit id, commit time), recorded when the jar is built |
| `/prometheus` | JVM, process and HTTP request metrics in the Prometheus text format, every series labelled `application="ctam-jomockapi"` |

```bash
curl -s http://localhost:8080/info     # which commit is this copy running?
```

- Health reports only the service's own availability, as a status: no components, details, groups or disk checks.
- The Kubernetes probes use the chart's defaults: `/health/readiness` for readiness, `/health/liveness` for liveness
  and start-up. `/api/v1/healthcheck` was removed (016, contract deviation D-9); it's now an ordinary `/api/` path, so
  it gets `401` without a token and `404` with one.
- Every other management endpoint is off: `/actuator`, `/env`, `/heapdump` and the rest return the ordinary `404`. An
  endpoint is switched on by its `management.endpoint.<id>.access` setting in `application.yml`; the exposure list
  alone can't keep one off.
- Nothing scrapes `/prometheus` yet (016 DF-14). The chart's default Prometheus path is already `/prometheus`, so a
  later change needs only `prometheus.enabled: true`.

## Reference data

Two routes serve every configured reference-data type through the same code:

| Route | Returns |
|-------|---------|
| `GET /api/v1/reference_data/{attribute_name}` | `{"results": [...]}`: every record, in ascending `id` order |
| `GET /api/v1/reference_data/{attribute_name}/{reference_id}` | One record, as a single object |

Eleven types are configured, one for every E-Links canonical name:

| Type | Records | Deprecated alias served |
|------|---------|-------------------------|
| `appointment_titles` | 194 | none: `appointment_title` returns `400` (served until 2026-12-17) |
| `base_locations` | 1,462, one per source row (1,276 distinct names) | none: `base_location` returns `400` |
| `contract_types` | 14 | none: `contract_type` returns `400` |
| `genders` | 4 | none: `gender` returns `400` |
| `judiciary_roles` | 164 | none: `judiciary_role` returns `400` |
| `locations` | 2,000, one per source row (1,523 distinct names) | none: `location` returns `400` |
| `location_types` | 16, one per source row (13 distinct names) | none: `location_type` returns `400` |
| `jurisdictions` | 5, one per source entry | none: `jurisdiction` returns `400` |
| `tickets` | 159, one per source row (152 distinct names) | none: `ticket` returns `400` |
| `ticket_categories` | 54, one per source row (53 distinct names) | none: `ticket_category` returns `400` |
| `ticket_category_types` | 5, one per source row (4 distinct names) | none: `ticket_category_type` returns `400` |

Base-location records also carry `type_id`, `parent_id` and `jurisdiction_id`, after `name`:
the E-Links ids of each location's type, parent location and jurisdiction (30 Courts, 34 Tribunals,
84 Magistrates, 86 Coroners), copied from the source data. Every `parent_id` is the id of a served
location, and every `type_id` the id of a served location type in the same jurisdiction. Every
`jurisdiction_id` is the id of a served jurisdiction. Appointment-title records don't have these
fields.

Location records carry the same three fields, after `name`. Unlike every other type, locations
keep the E-Links ids (1 to 2433, with gaps), so that parent references resolve: every non-null
`parent_id` is the id of another served location. The 142 top-level locations have
`"parent_id": null`; the field is never left out. Every `type_id` is the id of a served location
type with the same `jurisdiction_id`, and every `jurisdiction_id` the id of a served
jurisdiction. Base-location ids are not location ids: the two types are not linked by id.

Location-type records also keep the E-Links ids (1 to 16), so that every location's and base
location's `type_id` resolves. Every `jurisdiction_id` is the id of a served jurisdiction. Each
carries `jurisdiction_id` and then `integration_code` (E-Links' code for the type, e.g.
`MAGS_AC_LJA`), after `name`. Names repeat: "Region" three times and "AC"
twice, told apart by jurisdiction and integration code. Ids 7 and 14 are ended by the synthetic
date rule, although open locations still use them.

Jurisdiction records keep the E-Links ids too (30 Courts, 34 Tribunals, 84 Magistrates,
86 Coroners, 87 Skills), so that every location's, base location's and location type's
`jurisdiction_id` resolves. They carry no reference, boolean or text field, and none is ended.
Skills (87) is referenced by the ticket category Languages and the ticket category type Skills
Category.

Ticket records also keep the E-Links ids (289 to 1709, with gaps), so that People authorisations'
`ticket_id` values can refer to them later. Each carries `ticket_category_id`, after `name`: the
E-Links id of the ticket's category. Every `ticket_category_id` is the id of a served ticket
category. Seven names repeat, each in two categories.

Ticket-category records keep the E-Links ids too (31 to 88, with gaps). Each carries `type_id`,
`jurisdiction_id` and `parent_category_id`, after `name`. Categories form two levels: the 8
top-level categories have `"parent_category_id": null`, and every other category's parent is
top-level, in the same jurisdiction. Every `type_id` is the id of a served ticket category type in
the same jurisdiction. "Immigration and Asylum Chamber" is in both tiers.

Ticket-category-type records keep the E-Links ids too (1 to 5), so that every ticket category's
`type_id` resolves. Like location types, each carries `jurisdiction_id` and then `integration_code`
(e.g. `TRIBS_NAME`), after `name`; every `jurisdiction_id` is the id of a served jurisdiction.
"Court Type" appears twice, for Courts and for Magistrates. None is ended.

Contract-type records also carry `salaried`, after `name`: a JSON boolean, `true` for "Salaried"
and the ten salaried part-time working ("SPTW-…%") types, `false` for "Fee-paid", "Unknown" and
"Voluntary". Only contract-type records have it.

Each type decides which of the E-Links deprecated aliases it serves (constitution, Principle VII).
None is served now: the last one, `appointment_title`, was removed on 2026-12-17. The `aliases`
setting stays available for a type that needs one. Names are carried over exactly from the source, including non-ASCII characters
such as the en dash in "Royal Courts of Justice – Office of the Judge Advocate General", and
different real locations can share a name, so a name may appear on more than one record. Any
other attribute name returns `400`, an unknown id returns `404`, and any query parameter returns
`400`. Every error uses one shape:
`{"error": ..., "timestamp": ..., "traceId": ...}`.

```bash
curl -i http://localhost:8080/api/v1/reference_data/appointment_titles/70 \
  -H 'Authorization: Bearer local-dev-token'
```

### Authentication

Every route under `/api/` needs an `Authorization: Bearer <token>` header, with no exceptions. The health checks are
outside `/api/` and need no token.
A missing or wrong token gets `401` with `WWW-Authenticate: Bearer`.

- The default token, `local-dev-token`, is **not a secret**. It exists for local development and
  Postman.
- Set `JO_SECURITY_BEARER_TOKENS` to a comma-separated list to replace it, e.g.
  `JO_SECURITY_BEARER_TOKENS=token-a,token-b ./start.sh`.
- Authentication can't be switched off: the application refuses to start if the token list is
  empty or contains a blank entry.

An optional `X-Correlation-Id` request header (`^[A-Za-z0-9._-]{1,64}$`) is echoed on the response
and in `traceId`; otherwise a UUID is generated.

### Adding a reference-data type

No Java changes are needed, as long as the type's fields are among those below. Add two things:

1. **A fixture**: `src/main/resources/reference-data/<attribute_name>.json`, a JSON array of records
   with the fields `id`, `name`, `created_at`, `updated_at`, `start_date` and `end_date`, plus any
   reference fields, then any text fields and then any boolean fields the type declares (see below),
   after `name`. The rules
   (unique positive ids, unique trimmed names unless the type allows repeats, whole-second UTC timestamps,
   dates in order) are in [data-model.md §2](specs/002-reference-data-api/data-model.md), as amended
   by [003 FR-017](specs/003-base-locations-reference-data/spec.md). The application refuses to
   start if a fixture breaks one.
2. **A configuration entry** under `jo.reference-data.types` in `application.yml`:

   ```yaml
   jo:
     reference-data:
       types:
         - name: <attribute_name>            # lower-case letters and underscores
           aliases: [<deprecated_name>]      # optional
           fixture: classpath:reference-data/<attribute_name>.json
           reference-fields: [type_id, parent_id, jurisdiction_id, ticket_category_id, parent_category_id]   # optional: any of the five
           boolean-fields: [salaried]        # optional
           text-fields: [integration_code]   # optional
           unique-names: false               # optional: allow repeated names (default true)
           nullable-reference-fields: [parent_id]   # optional: declared reference fields that may be null
   ```

   `reference-fields` lists the ids of other types' records that the type's records carry. Every
   record must then have each declared field as a positive integer, and no record may have an
   undeclared one. Responses include a reference field only when the record has it. Names must be
   unique within the type unless it declares `unique-names: false`; ids must always be unique.

   `nullable-reference-fields` lists declared reference fields that may be null. Every record must
   still have each such field, as a positive integer or `null`, and responses write it as `null`
   when the record has no value. Start-up fails if a listed field isn't also in `reference-fields`.

   `boolean-fields` works the same way for yes/no fields: every record must have each declared
   field as a JSON `true` or `false` (not `null`, `0`/`1` or a string), and no record may have an
   undeclared one.

   `text-fields` works the same way for text: every record must have each declared field as a
   non-empty JSON string with no leading or trailing whitespace (not `null`, a number or a
   boolean), and no record may have an undeclared one. Responses write text fields after the
   reference fields.

   `reference-fields`, `boolean-fields` and `text-fields` choose from fixed sets (the
   `ReferenceField`, `BooleanField` and `TextField` enums). A type that needs a field outside them
   needs a small, type-agnostic code change (a new enum constant and a record and response
   property), as 003, 004 and 008 made.

The new type is then served by both routes, with the same authentication, validation and errors,
and appears in the OpenAPI `attribute_name` enum. `ReferenceDataExtensionIntegrationTest` shows
this working for a type declared only in test properties.

Tests to update for a new type:

- `NoTypeSpecificCodeTest`: add the type's forbidden fragment, unless an existing one already covers its
  name (as `location` covers `location_types`); if a generic field name contains the singular, use the
  plural instead (as `jurisdictions`, `tickets` and `ticket_categories` do, because of `jurisdiction_id` and
  `ticket_category_id`). Otherwise use the singular, which also matches the plural (as `ticket_category_type`
  does).
- `ReferenceDataFixtureRulesTest`: add the fixture with its record count, distinct-name count,
  whether it has reference, text or boolean fields, and reference points.
- `ReferenceDataReferencesTest`: add a row for every reference field whose target type is served (the
  completeness check lists the missing ones), and an agreement row where a record and the record it
  refers to both hold a field that must match. If the type's field points at a different type from the
  field's usual target (as `ticket_categories`' `type_id` names a ticket category type, not a location
  type), add an entry to `TARGET_TYPE_OVERRIDES`, and a matching per-type pin to
  `ReferenceDataFixtureRulesTest`'s `PINNED_TYPE_REFERENCE_VALUES` while the target isn't served:
  overlapping ids can otherwise make a wrong reference pass.
- `ReferenceDataOpenApiContractTest`: update the `attribute_name` enum and description.
- `ReferenceDataFunctionalTest`: remove the names the type serves from the unsupported list.
- Add a functional test class, a smoke-test path and a Postman sub-folder for the type. The design is in
[`specs/002-reference-data-api/`](specs/002-reference-data-api/).

## People

Two routes serve synthetic judicial office holders, behind the same Bearer-token authentication,
correlation IDs and error shape as reference data (`specs/013-people-api/`,
[contract](specs/013-people-api/contracts/people-api.md)):

| Route | Parameters |
|---|---|
| `GET /api/v1/people` | `updated_since` (required, `YYYY-MM-DD`; returns office holders whose `last_updated` is on or after it), `page` (default 1), `per_page` (default 50), `include_previous_appointments` (`true` or `false`, default `false`) |
| `GET /api/v1/people/{id}` | `id` (a UUID, either case), `include_previous_appointments` |

A search returns `{"results": [...], "pagination": {"results", "pages", "current_page",
"results_per_page", "more_pages"}}`, ordered by `last_updated`, then `id`. `page` and `per_page`
accept any positive whole number up to 2^63−1; a page past the last is empty. The single route
returns the same object a search returns for that office holder.

```bash
curl -s 'http://localhost:8080/api/v1/people?updated_since=2025-06-01&per_page=10' \
  -H 'Authorization: Bearer local-dev-token'
```

**Previous appointments.** An appointment is current when its `end_date` is null or on or after
the configured reference date, `2026-01-01` by default, never today's date (deviation D-8). Without
`include_previous_appointments=true`, `appointments` holds only current appointments, and
`authorisations_with_dates` and `authorisations` only the authorisations under them.
`authorisations_current` and `judiciary_roles` never depend on the flag.

**Configuration** (`jo.people` in `application.yml`):

- `fixture`: the dataset, `classpath:people/office_holders.json` by default; override with
  `JO_PEOPLE_FIXTURE`, e.g. `JO_PEOPLE_FIXTURE=file:/path/to/office_holders.json ./start.sh`.
- `reference-date`: override with `JO_PEOPLE_REFERENCE_DATE`.
- `reference-types`: which served reference-data type each People reference names (for example
  `gender-id: genders`). Type names live here, never in Java.

**Dataset.** 120 synthetic office holders, generated once and checked in
(`src/main/resources/people/office_holders.json`; rules in
[data-model.md § 4](specs/013-people-api/data-model.md)). Email addresses use the reserved
`.example` domain and phone numbers the Ofcom drama range `020 7946 0000` to `020 7946 0999`. The
fixture holds only reference ids; every name beside them (`sex`, `gender`, `role_name`,
`contract_type`, `court_name`, `court_type`, `location`, `type`, judiciary role `name`, `ticket`,
an authorisation's `jurisdiction`) is read from the served reference data at start-up, so it always
agrees with it. `PeopleFixtureRulesTest` checks the generation rules and `PeopleReferencesTest` that
every reference resolves.

**Start-up validation.** Any configured fixture is validated at start-up: required keys and types,
unique ids, reserved contact ranges, one current principal appointment, dates in order, every
reference resolving, and each authorisation within its appointment. If a rule fails, the service
refuses to start with a message such as `Invalid People fixture <location>: duplicate id (office
holder <id>)`. An empty fixture (`[]`) is valid.

**Errors.**

| Status | When | `error` |
|---|---|---|
| 400 | `updated_since` missing or empty | `updated_since is required.` |
| 400 | `updated_since` malformed, with a time part, or not a real date | `updated_since must be a valid date.` |
| 400 | bad `page` or `per_page` | `page must be a positive whole number.` (or `per_page ...`) |
| 400 | flag not exactly `true` or `false` | `include_previous_appointments must be true or false.` |
| 400 | a parameter the route doesn't define | `Unsupported query parameter.` |
| 400 | a parameter given twice | `Query parameters must not be repeated.` |
| 400 | `id` not a UUID | `id must be a UUID.` |
| 404 | no office holder has the `id` | `Person not found.` |
| 401, 404, 405, 406, 500 | as for every route | the shared messages |

**Deferred items.** This feature closes the reference-data features' People items: 004 DF-2
(contract types), 005 DF-3 (genders), 006 DF-4 (judiciary roles), 007 DF-6 (locations) and 010
DF-9 (tickets). DF-11 (the leavers and deleted routes) is closed: by 017 for leavers (see [Leavers](#leavers)) and by
018 for deleted records (see [Deleted](#deleted)). Both reuse this feature's pagination and query-parameter components,
and their data is coherent with the office holders'.

## Leavers

`GET /api/v1/leavers` (E-Links `GET /api/v5/leavers`, "Get leavers", under the "People" tag) searches synthetic
judicial office holders who have left. It sits behind the same Bearer-token authentication, correlation IDs and error
shape as the People routes (`specs/017-leavers-api/`, [contract](specs/017-leavers-api/contracts/leavers-api.md)).

| Parameter | Rule |
|---|---|
| `left_since` | Required, `YYYY-MM-DD` only. Returns the leavers whose `left_on` is on or after it; `last_updated` plays no part. |
| `page` | Default 1. Any positive whole number up to 2^63−1, leading zeros allowed. |
| `per_page` | Default 50. As `page`. |

No other parameter is accepted (`updated_since` and `include_previous_appointments` belong to People and return
`400`), and none may be repeated. A response is `{"results": [...], "pagination": {...}}`, with the same pagination
block as People, ordered by `left_on`, then `id`. Each leaver has exactly six fields, none null: `id` (lower-case
UUID), `per_id` (integer), `personal_code` (digits), `leaver` (always `true`), `left_on` and `last_updated`
(`YYYY-MM-DD`, `last_updated` never before `left_on`). Responses never depend on the clock.

```bash
curl -s 'http://localhost:8080/api/v1/leavers?left_since=2022-09-08&per_page=10' \
  -H 'Authorization: Bearer local-dev-token'
```

**Configuration.** `jo.leavers.fixture` in `application.yml`: `classpath:people/leavers.json` by default; override
with `JO_LEAVERS_FIXTURE`, e.g. `JO_LEAVERS_FIXTURE=file:/path/to/leavers.json ./start.sh`. Leavers name no reference
data and use no reference date.

**Dataset.** 60 synthetic leavers, generated once and checked in (`src/main/resources/people/leavers.json`; rules
LG-1 to LG-9 in [data-model.md § 3](specs/017-leavers-api/data-model.md)). `per_id` runs from 800001 to 800060 and
`personal_code` from 8100001 upward, so neither range meets the office holders'. Every `left_on` falls between 2019 and
2025, on or before the People reference date, and covers every month of the year; two dates are shared. Leavers and
current office holders are different people: no leaver is found on the People routes, and no `id`, `per_id` or
`personal_code` is shared. `LeaversFixtureRulesTest` checks the generation rules, including that last one against
`office_holders.json`.

**Start-up validation.** Any configured fixture is checked at start-up (rules L-1 to L-8 in
[data-model.md § 4](specs/017-leavers-api/data-model.md)): a JSON array; exactly the six keys, each present, non-null
and of its type; a lower-case UUID `id`, a positive `per_id` and a digits-only `personal_code`, each unique; `leaver`
`true`; `last_updated` on or after `left_on`; and no identifier shared with an office holder in the configured People
data. The first broken rule stops start-up with a message such as `Invalid leavers fixture <location>: per_id 900001
is also an office holder's (leaver <id>)`. An empty fixture (`[]`) is valid.

**Errors.**

| Status | When | `error` |
|---|---|---|
| 400 | `left_since` missing or empty | `left_since is required.` |
| 400 | `left_since` malformed, with a time part, or not a real date | `left_since must be a valid date.` |
| 400 | bad `page` or `per_page` | `page must be a positive whole number.` (or `per_page ...`) |
| 400 | a parameter the route doesn't define | `Unsupported query parameter.` |
| 400 | a parameter given twice | `Query parameters must not be repeated.` |
| 401, 404, 405, 406, 500 | as for every route | the shared messages |

Checks run in this order, and the first failure decides the response: the token (`401`); the path, method and `Accept`
header (`404`, `405`, `406`); undefined or repeated parameters; then `left_since`, `page` and `per_page`. The Swagger
documents only `200` and `401` for this route; the other statuses are contract deviation **D-10**, as D-7 is for
People.

**Deferred items.** This feature closed 013's DF-11 for the leavers route; 018 closed it for the deleted route (see
[Deleted](#deleted)).

## Deleted

`GET /api/v1/deleted` (E-Links `GET /api/v5/deleted`, "Get deleted", under the "People" tag) searches synthetic
judicial office holders whose records have been deleted. It sits behind the same Bearer-token authentication,
correlation IDs and error shape as the People and leavers routes (`specs/018-deleted-api/`,
[contract](specs/018-deleted-api/contracts/deleted-api.md)).

| Parameter | Rule |
|---|---|
| `deleted_since` | Required, `YYYY-MM-DD` only. Returns the records whose `deleted_on` is on or after it; `last_updated` plays no part. |
| `page` | Default 1. Any positive whole number up to 2^63−1, leading zeros allowed. |
| `per_page` | Default 50. As `page`. |

No other parameter is accepted (`updated_since`, `include_previous_appointments` and `left_since` belong to other
routes and return `400`), and none may be repeated. A response is `{"results": [...], "pagination": {...}}`, with the
same pagination block as People and leavers, ordered by `deleted_on`, then `personal_code` (compared as text). Each
record has exactly four fields, none null, and no `id` or `per_id`: `personal_code` (digits; the only identifier),
`deleted` (always `true`), `deleted_on` and `last_updated` (`YYYY-MM-DD`, `last_updated` never before `deleted_on`).
Responses never depend on the clock.

```bash
curl -s 'http://localhost:8080/api/v1/deleted?deleted_since=2022-08-17&per_page=10' \
  -H 'Authorization: Bearer local-dev-token'
```

**Configuration.** `jo.deleted.fixture` in `application.yml`: `classpath:people/deleted.json` by default; override
with `JO_DELETED_FIXTURE`, e.g. `JO_DELETED_FIXTURE=file:/path/to/deleted.json ./start.sh`. Deleted records name no
reference data and use no reference date.

**Dataset.** 40 synthetic records, generated once and checked in (`src/main/resources/people/deleted.json`; rules
DG-1 to DG-9 in [data-model.md § 3](specs/018-deleted-api/data-model.md)), so a default search returns them all on one
page. `personal_code` runs from 7100001 upward in steps of 7, so it meets neither the office holders' nor the leavers'
codes. Every `deleted_on` falls between 2019 and 2025, on or before the People reference date, and covers every month
of the year; one date is shared. Deleted people, leavers and current office holders are different people: no
`personal_code` is shared. `DeletedFixtureRulesTest` checks the generation rules, including that last one against
`office_holders.json` and `leavers.json`.

**Start-up validation.** Any configured fixture is checked at start-up (rules D-1 to D-7 in
[data-model.md § 4](specs/018-deleted-api/data-model.md)): a JSON array; a digits-only `personal_code` and exactly the
four keys, each present, non-null and of its type; `personal_code` unique, compared as exact text (so `"07100001"` and
`"7100001"` are different codes); `deleted` `true`; `last_updated` on or after `deleted_on`; and no `personal_code`
shared with an office holder in the configured People data or a leaver in the configured leavers data. The first
broken rule stops start-up with a message such as `Invalid deleted fixture <resource>: personal_code 8100001 is also a
leaver's (deleted record 8100001)`. An empty fixture (`[]`) is valid.

**Errors.**

| Status | When | `error` |
|---|---|---|
| 400 | `deleted_since` missing or empty | `deleted_since is required.` |
| 400 | `deleted_since` malformed, with a time part, or not a real date | `deleted_since must be a valid date.` |
| 400 | bad `page` or `per_page` | `page must be a positive whole number.` (or `per_page ...`) |
| 400 | a parameter the route doesn't define | `Unsupported query parameter.` |
| 400 | a parameter given twice | `Query parameters must not be repeated.` |
| 401, 404, 405, 406, 500 | as for every route | the shared messages |

Checks run in this order, and the first failure decides the response: the token (`401`); the path, method and `Accept`
header (`404`, `405`, `406`); undefined or repeated parameters; then `deleted_since`, `page` and `per_page`. The
Swagger documents only `200` and `401` for this route; the other statuses are contract deviation **D-11**, as D-7 is
for People and D-10 for leavers.

**Deferred items.** This feature closes 013's DF-11 in full and opens none.

## Jenkins pipeline, preview and AAT

The service is also built by the shared HMCTS Jenkins pipeline (product `ctam`, component `jomockapi`). It deploys
each pull request to the AKS **preview** environment and tests it there. On `master` it deploys to **AAT**, with
bearer tokens from Azure Key Vault. GitHub Actions (`.github/workflows/`) stays the merge gate. Design:
`specs/014-jenkins-preview-deployment/` (preview) and `specs/015-aat-deployment-key-vault/` (AAT).

**What runs on a pull request** (`Jenkinsfile_CNP`, library pinned to `Infrastructure@2.13.5`):

| Stage | Runs | Notes |
|---|---|---|
| Build | `./gradlew assemble` | produces `build/libs/ctam-jomockapi.jar` |
| Test | `./gradlew check` | the four suites, Checkstyle and coverage, **without** the OWASP scan (see below) |
| Security | `./gradlew dependencyCheckAggregate` | against the shared HMCTS vulnerability database; fails on **any** unsuppressed CVE, stricter than GitHub Actions' CVSS 7.0 |
| Sonar | `./gradlew sonarqube` | only if active on the Jenkins instance |
| Docker build | `Dockerfile` | `hmctsprod.azurecr.io/base/java:25-distroless`, port 8080 |
| Deploy | `charts/ctam-jomockapi` | one copy per pull request, named `ctam-jomockapi`; the address is in the Jenkins log |
| Smoke, then functional | `./gradlew smoke`, `./gradlew functional` | against the preview copy (`TEST_URL`) |

`check` skips the OWASP scan only when `JENKINS_URL` is set, because the Security stage runs it. Locally and in
GitHub Actions nothing changes.

**Preview copies** are removed at the end of each run. Label the pull request `enable_keep_helm` to keep it and
call it yourself (with the preview token, below). `only_deploy` skips the tests and deliberately fails the
build. Pull requests from forks follow HMCTS's standard Jenkins policy.

**`master`** is the route to live. The library, and the Jenkins organisation that discovers branches, only treat a
branch named exactly `master` that way. A `master` build does the same stages as a pull request, then:

1. installs or upgrades a test copy in AAT (`ctam-jomockapi-staging`, at `https://ctam-jomockapi-staging.aat.platform.hmcts.net`);
2. runs smoke and functional against it with the token from Key Vault `ctam-aat`;
3. keeps the copy running (`Jenkinsfile_CNP` skips the library's "Uninstall Helm Release - aat" stage, which Jenkins
   may show as failed although the build passes);
4. publishes the chart and tags the image `prod-<sha>-<time>`.

The long-lived AAT copy, `http://ctam-jomockapi-aat.service.core-compute-aat.internal`, is run by Flux
(`cnp-flux-config`). Nothing deploys to production yet (DF-13). Until the default branch is renamed from `main` to
`master`, Jenkins does nothing on the default branch. The rename and the other steps outside this repository are in
[`specs/015-aat-deployment-key-vault/rollout-checklist.md`](specs/015-aat-deployment-key-vault/rollout-checklist.md),
in order.

**Nightly** (`Jenkinsfile_nightly`): every weekday at about 07:00 on `master`, it builds, runs `check` and the
dependency check, and deploys nothing. The nightly Jenkins folder only discovers `master`.

**The chart**: raise `version` in `charts/ctam-jomockapi/Chart.yaml` in every pull request that changes the chart (the
pipeline enforces it). Probes use the chart's defaults, `/health/readiness` and `/health/liveness`. After deploying, the pipeline itself polls `GET /health` (its library hard-codes that path), which
answers `{"status":"UP"}`.

### Bearer tokens by environment

The service reads `${JO_SECURITY_BEARER_TOKENS:local-dev-token}` (comma-separated tokens), so where the tokens come
from depends on the environment:

| Environment | Source | Falls back to `local-dev-token`? |
|---|---|---|
| Local (`./start.sh`) | none: `local-dev-token` (tests use `test-token`) | n/a |
| Preview (pull requests) | `ctam-preview-token`, from `Jenkinsfile_CNP` through `values.preview.template.yaml` | No: a missing token renders `""` and start-up fails |
| AAT (pipeline copy and Flux copy) | Key Vault `ctam-aat`, secret `jomockapi-bearer-tokens`, mounted at `/mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS` | No: the import is mandatory, so a missing mount, missing secret or blank value stops start-up |
| Production (DF-13) | Key Vault `ctam-prod`, same secret name | No |

#### Bearer tokens on preview

A preview copy accepts only the preview token, **`ctam-preview-token`**, defined once in `Jenkinsfile_CNP` as
`env.TEST_BEARER_TOKEN`. The pipeline substitutes it into `charts/ctam-jomockapi/values.preview.template.yaml` as
`JO_SECURITY_BEARER_TOKENS`, and the smoke and functional tests send the same value, so the two can't drift apart.
It is never `local-dev-token` or `test-token`, and a preview copy refuses `local-dev-token`. If the token were
missing, the variable would be empty and the copy wouldn't start, so it can never fall back to `local-dev-token`.

Preview reads no Key Vault (014 amendment 2026-11-23, kept by 015 on 2026-12-04). The token is committed on purpose:

- a preview copy serves only synthetic data;
- it is reachable only on HMCTS's internal preview network;
- it is removed after each run;
- a pull request's code never holds the AAT token.

`values.preview.template.yaml` therefore switches the vault mount off (`disableKeyVaults: true`) and makes the
secrets import `optional:`.

#### Bearer tokens on AAT

The chart (`charts/ctam-jomockapi/values.yaml`) mounts Key Vault `ctam-<environment>`. In AAT that is `ctam-aat`,
secret `jomockapi-bearer-tokens`, as the file `/mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS`. The chart also sets
`SPRING_CONFIG_IMPORT=configtree:/mnt/secrets/ctam/`, deliberately without `optional:`.

- **Identity**: the pod reads the vault as service account `ctam` through workload identity (managed identity
  `ctam-aat-mi`, set up in `cnp-flux-config`).
- **Pipeline**: on `master`, `Jenkinsfile_CNP` loads the same secret into `TEST_BEARER_TOKEN`, so the AAT tests send
  a token the copy accepts (the first, if there are several).
- **Never set `JO_SECURITY_BEARER_TOKENS`** in AAT values or a Flux patch: an environment variable outranks the
  mounted file.

Add or rotate the tokens (one value, comma-separated if several; never commit or paste them anywhere shared):

```bash
az keyvault secret set --vault-name ctam-aat --name jomockapi-bearer-tokens --value "$NEW_TOKENS" -o none
kubectl -n ctam rollout restart deployment ctam-jomockapi-java     # a pod reads the mounted value at start-up
```

#### Checking an AAT copy

From the HMCTS network:

```bash
H=http://ctam-jomockapi-aat.service.core-compute-aat.internal
curl -s $H/health                                                                                       # {"status":"UP"}
curl -s $H/info                                                                                         # the commit it runs
curl -s -o /dev/null -w '%{http_code}\n' -H 'Authorization: Bearer local-dev-token' $H/api/v1/reference_data/genders  # 401
TEST_URL=$H TEST_BEARER_TOKEN="$AAT_TOKEN" ./gradlew smoke                                               # token read from the vault by you
npx newman run postman/ctam-jomockapi.postman_collection.json -e postman/ctam-jomockapi.aat.postman_environment.json \
  --env-var bearerToken="$AAT_TOKEN"
```

The AAT Postman environment holds the address but no token, because the token must not be committed. Checking the
pod's secret mount and environment is covered by the rollout checklist, step 6.

### Running the deployed-copy tests yourself

`smoke` and `functional` test any running copy. They are not part of `check`.

```bash
./start.sh                                                                    # in another terminal
TEST_URL=http://localhost:8080 TEST_BEARER_TOKEN=local-dev-token ./gradlew smoke functional
```

- `TEST_URL`: the copy's address (a trailing `/` is fine). `TEST_BEARER_TOKEN`: an accepted token; if it holds
  several comma-separated tokens, the first is used. Both are required: without them the tasks fail at once.
- `smoke` runs `DeploymentSmokeTest`: the health checks and operational endpoints, `404` for other management paths,
  one reference-data route, one People route, `401` without a token, and `401` for `local-dev-token` (skipped when
  that is the token you supplied). It has no time limits.
- `functional` runs every functional scenario. Scenarios that can only run in-process are tagged
  `in-process-only` and excluded: currently **none**.
- Results: `build/test-results/smoke/` and `build/test-results/functional/`.

### Before the first Jenkins build (outside this repository)

Preview needs no Key Vault, managed identity or Terraform. AAT needs the Key Vault secret, the Flux namespace with
workload identity, the default branch renamed to `master`, and a Flux release. These steps are listed in order in
[`specs/015-aat-deployment-key-vault/rollout-checklist.md`](specs/015-aat-deployment-key-vault/rollout-checklist.md).
The vault `ctam-aat` and the identity `ctam-aat-mi` already exist (`hmcts/ctam-shared-infrastructure`).


| Prerequisite | Usually done by |
|---|---|
| Register the `ctam` product and team in the HMCTS Jenkins team configuration, including the container registry it publishes to | platform team, on request |
| The `ctam` namespace in the preview cluster | platform team |
| The repository discovered by the HMCTS Jenkins GitHub organisation, with the Jenkins check reporting on pull requests | platform team |
