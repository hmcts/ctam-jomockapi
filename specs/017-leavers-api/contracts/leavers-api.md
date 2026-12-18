# Contract: Leavers API

**Feature**: `017-leavers-api` | The authoritative field list is the spec's Records section. This document is the HTTP contract that the tests and the OpenAPI document must match.

The route accepts `GET` only and requires `Authorization: Bearer <token>`. It accepts an optional `X-Correlation-Id` request header, and every response carries `X-Correlation-Id`. Every body is `Content-Type: application/json`, and errors use the shared `ErrorResponse` shape (`error`, `timestamp`, `traceId`). Everything here is as for 013's People routes (`specs/013-people-api/contracts/people-api.md`).

## `GET /api/v1/leavers`

E-Links: `GET /api/v5/leavers`, "Get leavers", tag "People". OpenAPI: `operationId` `searchLeavers`, tag "People".

| Query parameter | Required | Schema | Default | Rule |
|---|---|---|---|---|
| `left_since` | yes | string, `format: date` | — | `YYYY-MM-DD`, a real date; matches `left_on >= left_since` |
| `page` | no | integer, `format: int64`, `minimum: 1` | `1` | decimal digits, leading zeros allowed, ≤ 2^63−1 |
| `per_page` | no | integer, `format: int64`, `minimum: 1` | `50` | as `page` |

No other parameter is accepted, and none may be repeated. The parameters are checked in the order `left_since`, `page`, `per_page`.

**200**: a `LeaverApiResponse`.

```json
{
  "results": [
    {
      "id": "3f0c2a9e-…",
      "per_id": 800001,
      "personal_code": "8100001",
      "leaver": true,
      "left_on": "2019-02-11",
      "last_updated": "2019-02-11"
    }
  ],
  "pagination": {
    "results": 60,
    "pages": 2,
    "current_page": 1,
    "results_per_page": 50,
    "more_pages": true
  }
}
```

- `results` is ordered by `left_on`, then `id`, ascending.
- Each element has exactly the six fields shown, every one required and non-null.
- A page past the last returns `"results": []`, with the other pagination fields as for any page.
- A search matching nothing returns `"results": []` with `results` `0`, `pages` `0` and `more_pages` `false`.

## Errors

| Case | Status | `error` |
|---|---|---|
| `left_since` missing or empty | 400 | `left_since is required.` |
| `left_since` malformed, a date-time, or not a real date | 400 | `left_since must be a valid date.` |
| `page` not a positive whole number ≤ 2^63−1 | 400 | `page must be a positive whole number.` |
| `per_page` not a positive whole number ≤ 2^63−1 | 400 | `per_page must be a positive whole number.` |
| An undefined query parameter (including `updated_since` and `include_previous_appointments`) | 400 | `Unsupported query parameter.` |
| A query parameter given more than once | 400 | `Query parameters must not be repeated.` |
| Trailing slash or extra segment | 404 | `Resource not found.` |
| Missing or invalid token (checked first) | 401 | `Unauthorized. Invalid or missing token.`, with `WWW-Authenticate: Bearer` |
| Method other than `GET` | 405 | `Method not allowed.` |
| `Accept` excludes `application/json` | 406 | `Not acceptable.` |
| Unexpected fault | 500 | `Internal server error.` |

Precedence (EC-009): 401 → 404/405/406 (route, method, media type; a `406` comes before any parameter check, even
with no `left_since`) → repeated → undefined parameter → `left_since` → `page` → `per_page`.

Only `200` and `401` are in the E-Links Swagger. The other statuses are contract deviation D-10 (spec).

## OpenAPI document

- **Path:** `/api/v1/leavers` with one `get` operation, `searchLeavers`, under the tag "People".
- **Parameters:** the three above, with the types, formats, required flags, minimums and defaults shown.
- **Responses:**
  - `200` with the `LeaverApiResponse` schema (`results`: array of `LeaverResponse`; `pagination`: `PaginationResponse`; both required);
  - `400` with `ErrorResponse`;
  - `401`, `406` and `500` from the shared customiser.
- **`LeaverResponse`:** all six properties are required, with `id` `format: uuid`, `per_id` `format: int64`, and `left_on` and `last_updated` `format: date`.
- **Security:** bearer authentication, as for People.
- **Headers:** `X-Correlation-Id` as a request parameter and a response header, from the shared customiser.
