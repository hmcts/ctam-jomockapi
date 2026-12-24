# Contract: Deleted API

**Feature**: `018-deleted-api` | The authoritative field list is the spec's Records section. This document is the HTTP contract that the tests and the OpenAPI document must match.

The route accepts `GET` only and requires `Authorization: Bearer <token>`. It accepts an optional `X-Correlation-Id` request header, and every response carries `X-Correlation-Id`. Every body is `Content-Type: application/json`, and errors use the shared `ErrorResponse` shape (`error`, `timestamp`, `traceId`). Everything here is as for 017's leavers route (`specs/017-leavers-api/contracts/leavers-api.md`).

## `GET /api/v1/deleted`

E-Links: `GET /api/v5/deleted`, "Get deleted", tag "People". OpenAPI: `operationId` `searchDeleted`, tag "People".

| Query parameter | Required | Schema | Default | Rule |
|---|---|---|---|---|
| `deleted_since` | yes | string, `format: date` | — | `YYYY-MM-DD`, a real date; matches `deleted_on >= deleted_since` |
| `page` | no | integer, `format: int64`, `minimum: 1` | `1` | decimal digits, leading zeros allowed, ≤ 2^63−1 |
| `per_page` | no | integer, `format: int64`, `minimum: 1` | `50` | as `page` |

No other parameter is accepted, and none may be repeated. The parameters are checked in the order `deleted_since`, `page`, `per_page`.

**200** ("The found deleted users"): a `DeletedApiResponse`.

```json
{
  "results": [
    {
      "personal_code": "7100001",
      "deleted": true,
      "deleted_on": "2019-02-11",
      "last_updated": "2019-02-11"
    }
  ],
  "pagination": {
    "results": 40,
    "pages": 1,
    "current_page": 1,
    "results_per_page": 50,
    "more_pages": false
  }
}
```

- `results` is ordered by `deleted_on`, then `personal_code` (compared as text), ascending.
- Each element has exactly the four fields shown, every one required and non-null. There is no `id` or `per_id`.
- A page past the last returns `"results": []`, with the other pagination fields as for any page.
- A search matching nothing returns `"results": []` with `results` `0`, `pages` `0` and `more_pages` `false`.

## Errors

| Case | Status | `error` |
|---|---|---|
| `deleted_since` missing or empty | 400 | `deleted_since is required.` |
| `deleted_since` malformed, a date-time, or not a real date | 400 | `deleted_since must be a valid date.` |
| `page` not a positive whole number ≤ 2^63−1 | 400 | `page must be a positive whole number.` |
| `per_page` not a positive whole number ≤ 2^63−1 | 400 | `per_page must be a positive whole number.` |
| An undefined query parameter (including `updated_since`, `include_previous_appointments` and `left_since`) | 400 | `Unsupported query parameter.` |
| A query parameter given more than once | 400 | `Query parameters must not be repeated.` |
| Trailing slash or extra segment | 404 | `Resource not found.` |
| Missing or invalid token (checked first) | 401 | `Unauthorized. Invalid or missing token.`, with `WWW-Authenticate: Bearer` |
| Method other than `GET` | 405 | `Method not allowed.` |
| `Accept` excludes `application/json` | 406 | `Not acceptable.` |
| Unexpected fault | 500 | `Internal server error.` |

Precedence (EC-009): 401 → 404/405/406 (route, method, media type; a `406` comes before any parameter check, even
with no `deleted_since`) → repeated → undefined parameter → `deleted_since` → `page` → `per_page`.

Only `200` and `401` are in the E-Links Swagger. The other statuses are contract deviation D-11 (spec).

## OpenAPI document

- **Path:** `/api/v1/deleted` with one `get` operation, `searchDeleted`, under the tag "People".
- **Parameters:** the three above, with the types, formats, required flags, minimums and defaults shown.
- **Responses:**
  - `200` with the `DeletedApiResponse` schema (`results`: array of `DeletedResponse`; `pagination`: `PaginationResponse`; both required);
  - `400` with `ErrorResponse`;
  - `401`, `406` and `500` from the shared customiser.
- **`DeletedResponse`:** all four properties are required, with `deleted_on` and `last_updated` `format: date`; no `id` or `per_id` property.
- **Security:** bearer authentication, as for People and leavers.
- **Headers:** `X-Correlation-Id` as a request parameter and a response header, from the shared customiser.
