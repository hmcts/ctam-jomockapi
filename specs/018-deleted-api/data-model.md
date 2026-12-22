# Data Model: Deleted API

**Feature**: `018-deleted-api` | **Date**: 2026-12-22 | **Spec**: [spec.md](./spec.md)

## 1. Response models (`domain/`)

### `DeletedResponse`

One deleted record. Four fields, all required, none nullable, written in this order (the Swagger schema's order):

| JSON field | Java component | Type | OpenAPI | Notes |
|------------|----------------|------|---------|-------|
| `personal_code` | `personalCode` | `String` | `string` | ASCII digits; the only identifier |
| `deleted` | `deleted` | `boolean` | `boolean` | Always `true` |
| `deleted_on` | `deletedOn` | `LocalDate` | `string`, `format: date` | `YYYY-MM-DD` |
| `last_updated` | `lastUpdated` | `LocalDate` | `string`, `format: date` | `YYYY-MM-DD`, on or after `deleted_on` |

There is no `id` and no `per_id` (FR-021).

### `DeletedApiResponse`

`{ "results": [DeletedResponse…], "pagination": PaginationResponse }`, both required, in that order. `PaginationResponse` is 013's, unchanged.

Both are Java records with `@JsonProperty` names and `@JsonPropertyOrder`, like `LeaverResponse` and `LeaverApiResponse`. Dates are written by the application's existing `LocalDate` serialisation (`YYYY-MM-DD`).

## 2. Fixture record (`entity/`)

### `DeletedRecord`

One deleted record as stored in `people/deleted.json`. It is a Lombok `@Value @Builder @Jacksonized` class like `LeaverRecord`, with boxed types so a missing value can't pass as `false`. Its fields are the four of `DeletedResponse` with the same JSON names: `personal_code` (`String`), `deleted` (`Boolean`), `deleted_on` (`LocalDate`) and `last_updated` (`LocalDate`).

A deleted record refers to no other data, so nothing is resolved at load. The repository holds `DeletedRecord`s directly, sorted, and `DeletedMapper` (MapStruct, `unmappedTargetPolicy = ERROR`) maps each to a `DeletedResponse`.

The fixture is a JSON array of such objects, keys in the order above:

```json
[
  {
    "personal_code": "7100001",
    "deleted": true,
    "deleted_on": "2019-02-11",
    "last_updated": "2019-02-11"
  }
]
```

## 3. Generation rules for the default fixture (DG-*)

These rules apply to the shipped `src/main/resources/people/deleted.json` only. `DeletedFixtureRulesTest` checks every one (FR-035). They are not checked at start-up.

- **DG-1**: exactly 40 records (FR-031, Clarifications Q3).
- **DG-2**: `personal_code`: seven ASCII digits, no leading zero, 7100001 upward in steps of 7, unique (FR-032).
- **DG-3**: `deleted` is `true` for every record.
- **DG-4**: every `deleted_on` is between 2019-01-01 and 2025-12-31, so on or before the configured People reference date (`jo.people.reference-date`, read from `application.yml`, default 2026-01-01). The values cover at least 5 distinct calendar years and every month of the year at least once (FR-035).
- **DG-5**: at least two records share a `deleted_on` (EC-002).
- **DG-6**: at least 8 records have `last_updated` equal to `deleted_on`, and at least 8 have `last_updated` 1 to 180 days after it. None is earlier (FR-033).
- **DG-7**: no record's `personal_code` equals that of any office holder in `src/main/resources/people/office_holders.json` or any leaver in `src/main/resources/people/leavers.json` (FR-034, SC-004).
- **DG-8**: the fixture is written with keys in § 2's order, two-space indentation and no `\u` escapes, as the People and leavers fixtures are.
- **DG-9**: records are written in ascending `personal_code` order (the generation order), not in served order, so the repository's sort is exercised.

## 4. Start-up rules for any configured fixture (D-*)

`FixtureDeletedRepository` loads the fixture named by `jo.deleted.fixture` once, at start-up. `DeletedDatasetValidator` checks it, and the first broken rule stops start-up with an `IllegalStateException` of the form:

```text
Invalid deleted fixture <resource>: <rule> (deleted record <personal_code>)
Invalid deleted fixture <resource>: <rule> (record at position <n>)
```

The position form is used when the record isn't an object or its `personal_code` is missing or malformed. Records are checked in fixture order, so the same broken fixture always reports the same first failure (Principle V).

| Rule | Check | Example message |
|------|-------|-----------------|
| D-1 | The resource exists, is valid JSON, and is an array (possibly empty) | `must be a JSON array of deleted records` |
| D-2 | Each record is a JSON object whose `personal_code` is a string of one or more ASCII digits | `personal_code must be digits only (record at position 3)` |
| D-3 | Exactly the four keys of § 2, each present and non-null and of its kind: `personal_code` a string, `deleted` a boolean, `deleted_on` and `last_updated` strict `YYYY-MM-DD` dates | `deleted_on is required (deleted record …)`; `id is not a known key (deleted record …)`; `deleted must be a boolean (deleted record …)` |
| D-4 | `personal_code` is unique within the fixture, compared as exact text | `duplicate personal_code (deleted record …)` |
| D-5 | `deleted` is `true` | `deleted must be true (deleted record …)` |
| D-6 | `last_updated` is on or after `deleted_on` | `last_updated must be on or after deleted_on (deleted record …)` |
| D-7 | No `personal_code` equals that of an office holder in the configured People dataset, then that of a leaver in the configured leavers dataset, compared as exact text | `personal_code 9100001 is also an office holder's (deleted record …)`; `personal_code 8100001 is also a leaver's (deleted record …)` |

Notes:
- **D-1 and D-3** use the shared `FixtureShape` (017 research R2). D-2 and D-3 run on the JSON tree before binding, so a missing key and a `null` are both caught.
- **D-2 folds in the identifier format** that 017 split between L-2 (`id` format) and L-4 (`personal_code` digits), because here the identifier is `personal_code`.
- **The order of checks** follows the table.
- **An empty array is valid** and needs nothing from the People or leavers datasets (EC-006).

## 5. Ordering and filtering

- **Held order**: ascending `deleted_on`, then ascending `personal_code` as text (`String.compareTo`). The repository sorts once at load (FR-012, EC-011).
- **Filter**: keep a record when `deleted_on` is not before `deleted_since` (FR-011). `last_updated` takes no part (EC-007).
- **Paging**: 013's `Paginator`, with defaults 1 and 50 (FR-013, FR-017, FR-018).

## 6. Configuration (`config/DeletedProperties`)

| Key | Environment variable | Default | Rule |
|-----|----------------------|---------|------|
| `jo.deleted.fixture` | `JO_DELETED_FIXTURE` | `classpath:people/deleted.json` | Required, non-blank; any Spring resource string |

## 7. Relationships

- **Deleted record ↔ office holder**: disjoint by `personal_code` (Clarifications Q1). Checked at start-up against the configured People data (D-7) and by the build test against the default files (DG-7).
- **Deleted record ↔ leaver**: disjoint by `personal_code`, checked the same way. The leavers' own rules are unchanged (FR-037).
- **Deleted record ↔ reference data**: none (FR-051).
- **DF-11**: closed in full by this feature.
