# Data Model: Leavers API

**Feature**: `017-leavers-api` | **Date**: 2026-12-18 | **Spec**: [spec.md](./spec.md)

## 1. Response models (`domain/`)

### `LeaverResponse`

One leaver. Six fields, all required, none nullable, written in this order (the Swagger schema's order):

| JSON field | Java component | Type | OpenAPI | Notes |
|------------|----------------|------|---------|-------|
| `id` | `id` | `String` | `string`, `format: uuid` | Lower case |
| `per_id` | `perId` | `long` | `integer`, `format: int64` | |
| `personal_code` | `personalCode` | `String` | `string` | ASCII digits |
| `leaver` | `leaver` | `boolean` | `boolean` | Always `true` |
| `left_on` | `leftOn` | `LocalDate` | `string`, `format: date` | `YYYY-MM-DD` |
| `last_updated` | `lastUpdated` | `LocalDate` | `string`, `format: date` | `YYYY-MM-DD`, on or after `left_on` |

### `LeaverApiResponse`

`{ "results": [LeaverResponse…], "pagination": PaginationResponse }`, both required, in that order. `PaginationResponse` is 013's, unchanged.

Both are Java records with `@JsonProperty` names and `@JsonPropertyOrder`, like `PeopleApiResponse`. Dates are written by the application's existing `LocalDate` serialisation (`YYYY-MM-DD`), as for People.

## 2. Fixture record (`entity/`)

### `LeaverRecord`

One leaver as stored in `people/leavers.json`. It is a Lombok `@Value @Builder @Jacksonized` class like `OfficeHolderRecord`, with boxed types so a missing value can't pass as `0` or `false`. Its fields are the six of `LeaverResponse` with the same JSON names: `id` (`String`), `per_id` (`Long`), `personal_code` (`String`), `leaver` (`Boolean`), `left_on` (`LocalDate`) and `last_updated` (`LocalDate`).

A leaver refers to no other data, so nothing is resolved at load. The repository holds `LeaverRecord`s directly, sorted, and `LeaversMapper` (MapStruct, `unmappedTargetPolicy = ERROR`) maps each to a `LeaverResponse`.

The fixture is a JSON array of such objects, keys in the order above:

```json
[
  {
    "id": "3f0c2a9e-…",
    "per_id": 800001,
    "personal_code": "8100001",
    "leaver": true,
    "left_on": "2019-02-11",
    "last_updated": "2019-02-11"
  }
]
```

## 3. Generation rules for the default fixture (LG-*)

These rules apply to the shipped `src/main/resources/people/leavers.json` only. `LeaversFixtureRulesTest` checks every one (FR-035). They are not checked at start-up.

- **LG-1**: exactly 60 records (FR-031).
- **LG-2**: `id`: lower-case version-4 UUID form, generated from a fixed seed; unique.
- **LG-3**: `per_id`: 800001 to 800060, unique. `personal_code`: seven digits, 8100001 upward in steps of 7, unique. Both ranges are disjoint from 013's G-3 ranges.
- **LG-4**: `leaver` is `true` for every record.
- **LG-5**: every `left_on` is between 2019-01-01 and 2025-12-31. That keeps it on or before the configured People reference date (`jo.people.reference-date`, read from `application.yml`, default 2026-01-01; Clarifications Q3). The `left_on` values cover at least 5 distinct calendar years and every month of the year, January to December, at least once (FR-035).
- **LG-6**: at least two records share a `left_on` (EC-002).
- **LG-7**: at least 10 records have `last_updated` equal to `left_on`, and at least 10 have `last_updated` 1 to 180 days after it. None is earlier (FR-033).
- **LG-8**: no record's `id`, `per_id` or `personal_code` equals that of any office holder in `src/main/resources/people/office_holders.json` (FR-034, SC-004).
- **LG-9**: the fixture is written with keys in § 2's order, two-space indentation and no `\u` escapes, as 013's People fixture is.

## 4. Start-up rules for any configured fixture (L-*)

`FixtureLeaversRepository` loads the fixture named by `jo.leavers.fixture` once, at start-up. `LeaversDatasetValidator` checks it, and the first broken rule stops start-up with an `IllegalStateException` of the form:

```text
Invalid leavers fixture <location>: <rule> (leaver <id>)
Invalid leavers fixture <location>: <rule> (record at position <n>)
```

The position form is used when the record isn't an object or its `id` is missing or malformed. Records are checked in fixture order, so the same broken fixture always reports the same first failure (Principle V).

| Rule | Check | Example message |
|------|-------|-----------------|
| L-1 | The resource exists, is valid JSON, and is an array (possibly empty) | `must be a JSON array of leavers` |
| L-2 | Each record is a JSON object whose `id` is a string holding a lower-case canonical UUID | `id must be a lower-case UUID (record at position 3)` |
| L-3 | Exactly the six keys of § 2, each present and non-null and of its kind: `id` and `personal_code` strings, `per_id` an integer, `leaver` a boolean, `left_on` and `last_updated` strict `YYYY-MM-DD` dates | `left_on is required (leaver …)`; `nickname is not a known key (leaver …)`; `per_id must be an integer (leaver …)` |
| L-4 | `per_id` > 0; `personal_code` is one or more ASCII digits | `per_id must be greater than 0 (leaver …)` |
| L-5 | `id`, `per_id` and `personal_code` are each unique within the fixture | `duplicate per_id (leaver …)` |
| L-6 | `leaver` is `true` | `leaver must be true (leaver …)` |
| L-7 | `last_updated` is on or after `left_on` | `last_updated must be on or after left_on (leaver …)` |
| L-8 | No `id`, `per_id` or `personal_code` equals that of an office holder in the configured People dataset | `per_id 900001 is also an office holder's (leaver …)` |

Notes:
- **L-1 to L-3** use the shared `FixtureShape` moved out of the People loader (research R2). L-2 and L-3 run on the JSON tree before binding, so a missing key and a `null` are both caught.
- **The order of checks** follows the table, which lists them from the cheapest and most basic upward.
- **An empty array is valid** and needs nothing from the People dataset (EC-006).

## 5. Ordering and filtering

- **Held order**: ascending `left_on`, then ascending `id`. The repository sorts once at load (FR-012).
- **Filter**: keep a leaver when `left_on` is not before `left_since` (FR-011). `last_updated` takes no part (EC-007).
- **Paging**: 013's `Paginator`, with defaults 1 and 50 (FR-013, FR-017, FR-018).

## 6. Configuration (`config/LeaversProperties`)

| Key | Environment variable | Default | Rule |
|-----|----------------------|---------|------|
| `jo.leavers.fixture` | `JO_LEAVERS_FIXTURE` | `classpath:people/leavers.json` | Required, non-blank; any Spring resource location |

## 7. Relationships

- **Leaver ↔ office holder**: disjoint by identity (Clarifications Q1). No leaver appears on the People routes, and no `id`, `per_id` or `personal_code` is shared. This is checked at start-up against the configured People data (L-8) and by the build test against the default files (LG-8).
- **Leaver ↔ reference data**: none (FR-051).
- **Leaver ↔ deleted (later feature, DF-11)**: the later feature must keep deleted people coherent with both datasets.
