# Data Model: Platform health, info and Prometheus metrics endpoints (016)

No stored data is added. The feature reports three kinds of value, all derived from the build or the running process.

## 1. Build information (`GET /info`)

Written into the jar when it is built (FR-002) and read unchanged at run time.

| Field | Type | Value | Rule |
|---|---|---|---|
| `build.name` | string | `ctam-jomockapi` | Project name (`settings.gradle`) |
| `build.artifact` | string | `ctam-jomockapi` | Same as the name |
| `build.group` | string | `uk.gov.hmcts.ctam.jo` | Gradle `group` |
| `build.version` | string | `0.0.1` | Gradle `version` (FR-026); raised only by hand |
| `build.time` | string, ISO-8601 instant | e.g. `2026-12-15T11:06:40.263Z` | Time of the build |
| `git.branch` | string | e.g. `master`, `PR-28` | Branch at build time (R-7) |
| `git.commit.id` | string, 7 hex characters | e.g. `adb8316` | Shortened commit id |
| `git.commit.time` | string, ISO-8601 instant | e.g. `2026-12-14T14:40:14Z` | Commit time |

Rules:

- The `build` object is always present. The `git` object is present only when the build ran in a git checkout, and is then complete; otherwise it is absent (FR-003, EC-001).
- No other top-level object or field (FR-001, FR-009). In particular, no `env`, `java`, `os` or `process` details.
- The OpenAPI document describes this shape with the documentation-only record `domain/BuildInfoResponse` (R-10).

## 2. Health status (`GET /health`, `/health/liveness`, `/health/readiness`)

The body is always `domain/HealthResponse`: one field, `status` (FR-022).

| Endpoint | Reflects | `status` and HTTP code |
|---|---|---|
| `/health/liveness` | Liveness state | `CORRECT` → `UP`, `200`; `BROKEN` → `DOWN`, `503` |
| `/health/readiness` | Readiness state | `ACCEPTING_TRAFFIC` → `UP`, `200`; `REFUSING_TRAFFIC` → `OUT_OF_SERVICE`, `503` |
| `/health` | Both | The worse of the two: `DOWN` beats `OUT_OF_SERVICE` beats `UP`; `503` unless `UP` |

No other contributor (disk space, ping, database, downstream) takes part (FR-021).

State transitions (Spring Boot application availability, R-12):

```text
Readiness:  REFUSING_TRAFFIC --(application started)--> ACCEPTING_TRAFFIC --(context closing / graceful shutdown)--> REFUSING_TRAFFIC
Liveness:   CORRECT --(something publishes BROKEN)--> BROKEN
```

Nothing in this service publishes `BROKEN` today, so liveness reports `UP` for as long as the process can answer.

## 3. Metric series (`GET /prometheus`)

Prometheus text exposition (`text/plain;version=0.0.4`), or OpenMetrics or protobuf when the caller asks (R-6).

| Family (examples) | Labels |
|---|---|
| `jvm_memory_used_bytes`, `jvm_gc_pause_seconds_*`, `jvm_threads_live_threads` | `application`, plus the framework's fixed labels (`area`, `id`, `gc`, `action`, `cause`, …) |
| `process_cpu_usage`, `process_uptime_seconds` | `application` |
| `http_server_requests_seconds_count`, `_sum`, `_max` | `application`, `method`, `uri`, `status`, `outcome`, `exception`, `error` |

Rules:

- Every series carries `application="ctam-jomockapi"` (FR-006).
- `uri` is a route template (`/api/v1/people/{id}`, `/api/v1/reference_data/{attribute_name}`, `/health`, `/health/**`, `/info`, `/prometheus`) or a fixed value: `UNKNOWN` for requests rejected before routing (for example a `401` from the authentication filter), `NOT_FOUND` for a `404` written before routing (unknown paths under `/health/`, research R-5) and `/**` for paths that match no route (FR-010, EC-005).
- No label holds a value from the request (path segment, query value or header).
