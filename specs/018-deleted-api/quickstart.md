# Quickstart: Deleted API

**Feature**: `018-deleted-api` | This is a validation guide. Behaviour details are in [contracts/deleted-api.md](./contracts/deleted-api.md) and [data-model.md](./data-model.md).

## Prerequisites

- JDK 25 on the path, and Node.js for `npx newman`.
- Run everything from the repository root, on branch `018-deleted-api`.

## 1. Quality gates

```bash
./gradlew check -PskipOwasp              # all four suites, Checkstyle, JaCoCo gate (CI runs the OWASP scan too)
./gradlew smokeTest -Dperf.strict=true   # SC-009 at the strict 100 ms p95 target
```

**Expected:**
- Both commands are green.
- These tests are among those run: `DeletedFunctionalTest`, `DeletedOpenApiContractTest`, `DeletedStartupIntegrationTest`, `DeletedFixtureRulesTest`, `FixtureDeletedRepositoryTest` and `DeletedSmokeTest`.
- `FixturePeopleRepositoryTest`, `FixtureLeaversRepositoryTest`, `NoTypeSpecificCodeTest` and every earlier golden file are unchanged and pass.

## 2. Run the service

```bash
./start.sh        # http://localhost:8080, token local-dev-token
```

## 3. Manual checks

Set `T='Authorization: Bearer local-dev-token'` and `B=http://localhost:8080/api/v1/deleted`. `<mid>` is the environment's `deletedMidDate` (research R9).

| # | Request | Expected |
|---|---|---|
| 1 | `curl -s -H "$T" "$B?deleted_since=2000-01-01" \| jq '.pagination'` | `{"results":40,"pages":1,"current_page":1,"results_per_page":50,"more_pages":false}` |
| 2 | `...&per_page=15&page=3` → `jq '(.results \| length), .pagination.pages, .pagination.more_pages'` | `10`, `3`, `false` |
| 3 | `...&page=2` | `"results": []`, `current_page` `2` |
| 4 | `"$B?deleted_since=2999-01-01"` | `results` `0`, `pages` `0`, `more_pages` `false` |
| 5 | `"$B?deleted_since=<mid>"` → `jq '.pagination.results'` | `20`; every `deleted_on >= <mid>`, by `deleted_on` then `personal_code` |
| 6 | `jq '.results[0] \| keys_unsorted'` on #1 | `["personal_code","deleted","deleted_on","last_updated"]` |
| 7 | `"$B"` | `400` "deleted_since is required." |
| 8 | `"$B?deleted_since=2025-06-01T00:00:00Z"` | `400` "deleted_since must be a valid date." |
| 9 | `"$B?deleted_since=2025-02-30"` | `400` "deleted_since must be a valid date." |
| 10 | `"$B?deleted_since=2000-01-01&page=0"` | `400` "page must be a positive whole number." |
| 11 | `"$B?deleted_since=2000-01-01&left_since=2000-01-01"` | `400` "Unsupported query parameter." |
| 12 | `"$B?deleted_since=2000-01-01&page=1&page=2"` | `400` "Query parameters must not be repeated." |
| 13 | `"$B/"` | `404` "Resource not found." |
| 14 | `curl -s -i "$B?deleted_since=2000-01-01"` (no token) | `401`, `WWW-Authenticate: Bearer` |
| 15 | `curl -s -X POST -H "$T" "$B"` | `405` |
| 16 | `curl -s -H "$T" "http://localhost:8080/api/v1/leavers?left_since=2000-01-01" \| jq .pagination.results` | unchanged from 017: `60` |

## 4. Swagger and Postman

- **Swagger UI** (`http://localhost:8080/swagger-ui/index.html`): the "People" tag lists `searchDeleted` beside `searchPeople`, `getPerson` and `searchLeavers`, with every parameter and status in the contract.
- **Postman:** with the service running, run:

  ```bash
  npx newman run postman/ctam-jomockapi.postman_collection.json \
    -e postman/ctam-jomockapi.postman_environment.json
  ```

  Expected: every request in "Deleted" and in the existing folders passes.

## 5. Configuration checks

- **Empty fixture:** create `/tmp/deleted-empty.json` containing `[]`, then run `JO_DELETED_FIXTURE=file:/tmp/deleted-empty.json ./start.sh`. The service starts, and #1 returns `"results": []` with `pages` `0`.
- **Duplicate code:** use a copy of the fixture with one `personal_code` duplicated. The service refuses to start with `Invalid deleted fixture …: duplicate personal_code (deleted record <code>)`.
- **Clash with an office holder:** use a copy with one `personal_code` set to `9100001`. The service refuses to start with `… personal_code 9100001 is also an office holder's (deleted record 9100001)`.
- **Clash with a leaver:** use a copy with one `personal_code` set to `8100001`. The service refuses to start with `… personal_code 8100001 is also a leaver's (deleted record 8100001)`.
