# Contract: operational endpoints (016)

These endpoints are outside the E-Links contract. They have no bearer token and no `X-Correlation-Id` (generated or echoed), and they accept `GET` only. For data shapes and rules, see [data-model.md](../data-model.md).

## Summary

| Method and path | Success | Other responses | Content type (no `Accept`, `*/*` or `application/json`) |
|---|---|---|---|
| `GET /health` | `200 {"status":"UP"}` | `503 {"status":"OUT_OF_SERVICE"}` or `{"status":"DOWN"}` | `application/json` |
| `GET /health/liveness` | `200 {"status":"UP"}` | `503 {"status":"DOWN"}` | `application/json` |
| `GET /health/readiness` | `200 {"status":"UP"}` | `503 {"status":"OUT_OF_SERVICE"}` | `application/json` |
| `GET /info` | `200` build information | none | `application/json` |
| `GET /prometheus` | `200` metrics | `406` for an `Accept` it can't produce, such as `application/json` | `text/plain;version=0.0.4;charset=utf-8` |

`GET /api/v1/healthcheck` is no longer served (amendment 3, contract deviation D-9). It answers like any unknown path under `/api/`: `401` without a valid token, the shared `404` with one, each with a correlation ID. The Kubernetes probes use `/health/readiness` and `/health/liveness`.

Every endpoint above:

- answers `405` with the shared `ErrorResponse` and `Allow: GET` for any method other than `GET` (`traceId` is `null`, since these paths have no correlation ID);
- answers `406` with the shared `ErrorResponse` for an `Accept` header it can't satisfy (for example `text/html` without `*/*`);
- ignores any `Authorization` header, so it never returns `401`.

`/health`, `/health/liveness`, `/health/readiness` and `/info` return the Actuator vendor type `application/vnd.spring-boot.actuator.v3+json` only if the caller asks for it.

## `GET /health`, `/health/liveness`, `/health/readiness`

```http
GET /health/readiness HTTP/1.1

HTTP/1.1 200
Content-Type: application/json

{"status":"UP"}
```

The body never contains `components`, `details` or `groups`.

**Change from 014:** `/health` used to return `{"status":"ok"}` from a hand-rolled controller (014 FR-024). It now returns `{"status":"UP"}`. Its path, open access and correlation-ID exemption are unchanged, and the Jenkins post-deploy check accepts any status of 300 or below.

## `GET /info`

```http
GET /info HTTP/1.1

HTTP/1.1 200
Content-Type: application/json

{"git":{"branch":"master","commit":{"id":"adb8316","time":"2026-12-14T14:40:14Z"}},
 "build":{"artifact":"ctam-jomockapi","name":"ctam-jomockapi","time":"2026-12-15T11:06:40.263Z",
          "version":"0.0.1","group":"uk.gov.hmcts.ctam.jo"}}
```

The `git` object is absent when the build had no git checkout. No other fields appear.

## `GET /prometheus`

```http
GET /prometheus HTTP/1.1

HTTP/1.1 200
Content-Type: text/plain;version=0.0.4;charset=utf-8

# HELP process_uptime_seconds The uptime of the Java virtual machine
# TYPE process_uptime_seconds gauge
process_uptime_seconds{application="ctam-jomockapi"} 6.321
http_server_requests_seconds_count{application="ctam-jomockapi",error="none",exception="none",method="GET",outcome="SUCCESS",status="200",uri="/api/v1/reference_data/{attribute_name}"} 1
...
```

Optional query parameters, provided by the framework:
- `includedNames`: comma-separated metric names to include.
- `format`: an alternative output format. An `Accept` of `application/openmetrics-text` also selects OpenMetrics.

## Blocked paths

All of these return the ordinary `404` `ErrorResponse` with a correlation ID, the same as any unknown path:

`/actuator`, `/actuator/health`, `/actuator/info`, `/actuator/prometheus`, `/env`, `/beans`, `/configprops`, `/heapdump`, `/threaddump`, `/loggers`, `/mappings`, `/metrics`, `/scheduledtasks`, `/caches`, `/conditions`, `/sbom`, `/startup`, `/shutdown`, `/httpexchanges`, `/logfile`, `/info/anything`, `/prometheus/anything`, `/health/anything`, `/health/diskSpace`, `/health/ping`. `GET /` is unchanged (`404`).
