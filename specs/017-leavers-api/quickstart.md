# Quickstart: Leavers API

**Feature**: `017-leavers-api` | This is a validation guide. Behaviour details are in [contracts/leavers-api.md](./contracts/leavers-api.md) and [data-model.md](./data-model.md).

## Prerequisites

- JDK 25 on the path, and Node.js for `npx newman`.
- Run everything from the repository root, on branch `017-leavers-api`.

## 1. Quality gates

```bash
./gradlew check -PskipOwasp              # all four suites, Checkstyle, JaCoCo gate (CI runs the OWASP scan too)
./gradlew smokeTest -Dperf.strict=true   # SC-009 at the strict 100 ms p95 target
```

**Expected:**
- Both commands are green.
- These tests are among those run: `LeaversFunctionalTest`, `LeaversOpenApiContractTest`, `LeaversStartupIntegrationTest`, `LeaversFixtureRulesTest`, `FixtureLeaversRepositoryTest` and `LeaversSmokeTest`.
- `FixturePeopleRepositoryTest`, `NoTypeSpecificCodeTest` and every earlier golden file are unchanged and pass.

## 2. Run the service

```bash
./start.sh        # http://localhost:8080, token local-dev-token
```

## 3. Manual checks

Set `T='Authorization: Bearer local-dev-token'` and `B=http://localhost:8080/api/v1/leavers`. `<mid>` is the environment's `leaversMidDate` (research R9).

| # | Request | Expected |
|---|---|---|
| 1 | `curl -s -H "$T" "$B?left_since=2000-01-01" \| jq '.pagination'` | `{"results":60,"pages":2,"current_page":1,"results_per_page":50,"more_pages":true}` |
| 2 | `...&page=2` → `jq '(.results \| length), .pagination.more_pages'` | `10`, `false` |
| 3 | `...&page=3` | `"results": []`, `current_page` `3` |
| 4 | `"$B?left_since=2999-01-01"` | `results` `0`, `pages` `0`, `more_pages` `false` |
| 5 | `"$B?left_since=<mid>&per_page=60"` | only `left_on >= <mid>`, by `left_on` then `id`, ascending |
| 6 | `jq '.results[0] \| keys_unsorted'` on #1 | `["id","per_id","personal_code","leaver","left_on","last_updated"]` |
| 7 | Take an `id` from #1; `curl -s -o /dev/null -w '%{http_code}' -H "$T" http://localhost:8080/api/v1/people/<id>` | `404` (leavers are not office holders) |
| 8 | `"$B"` | `400` "left_since is required." |
| 9 | `"$B?left_since=2025-06-01T00:00:00Z"` | `400` "left_since must be a valid date." |
| 10 | `"$B?left_since=2025-02-30"` | `400` "left_since must be a valid date." |
| 11 | `"$B?left_since=2000-01-01&page=0"` | `400` "page must be a positive whole number." |
| 12 | `"$B?left_since=2000-01-01&include_previous_appointments=true"` | `400` "Unsupported query parameter." |
| 13 | `"$B?left_since=2000-01-01&page=1&page=2"` | `400` "Query parameters must not be repeated." |
| 14 | `"$B/"` | `404` "Resource not found." |
| 15 | `curl -s -i "$B?left_since=2000-01-01"` (no token) | `401`, `WWW-Authenticate: Bearer` |
| 16 | `curl -s -X POST -H "$T" "$B"` | `405` |
| 17 | `curl -s -H "$T" "http://localhost:8080/api/v1/people?updated_since=2000-01-01" \| jq .pagination` | unchanged from 013: `results` 120, `pages` 3 |

## 4. Swagger and Postman

- **Swagger UI** (`http://localhost:8080/swagger-ui/index.html`): the "People" tag lists `searchLeavers` beside `searchPeople` and `getPerson`, with every parameter and status in the contract.
- **Postman:** with the service running, run:

  ```bash
  npx newman run postman/ctam-jomockapi.postman_collection.json \
    -e postman/ctam-jomockapi.postman_environment.json
  ```

  Expected: every request in "Leavers" and in the existing folders passes.

## 5. Configuration checks

- **Empty fixture:** create `/tmp/leavers-empty.json` containing `[]`, then run `JO_LEAVERS_FIXTURE=file:/tmp/leavers-empty.json ./start.sh`. The service starts, and #1 returns `"results": []` with `pages` `0`.
- **Duplicate id:** use a copy of the fixture with one `id` duplicated. The service refuses to start with `Invalid leavers fixture …: duplicate id (leaver <id>)`.
- **Clash with an office holder:** use a copy of the fixture with one `per_id` set to `900001`. The service refuses to start with `Invalid leavers fixture …: per_id 900001 is also an office holder's (leaver <id>)`.
