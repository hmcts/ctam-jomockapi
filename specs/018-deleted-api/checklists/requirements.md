# Specification Quality Checklist: Deleted API

**Purpose**: Validate specification completeness and quality before proceeding to planning
**Created**: 2026-12-22
**Feature**: [spec.md](../spec.md)

## Content Quality

- [x] No implementation details (languages, frameworks, APIs)
- [x] Focused on user value and business needs
- [x] Written for non-technical stakeholders
- [x] All mandatory sections completed

## Requirement Completeness

- [x] No [NEEDS CLARIFICATION] markers remain
- [x] Requirements are testable and unambiguous
- [x] Success criteria are measurable
- [x] Success criteria are technology-agnostic (no implementation details)
- [x] All acceptance scenarios are defined
- [x] Edge cases are identified
- [x] Scope is clearly bounded
- [x] Dependencies and assumptions identified

## Feature Readiness

- [x] All functional requirements have clear acceptance criteria
- [x] User scenarios cover primary flows
- [x] Feature meets measurable outcomes defined in Success Criteria
- [x] No implementation details leak into specification

## Notes

- Implementation details: as in 013 and 017, the spec states the HTTP contract (path, parameters, statuses, field names and types), which is what the feature delivers and what Principle I requires. Class names from the user's description (`QueryParameterParser`, `Paginator`, `DeclaredQueryParametersInterceptor`, `FixtureShape`, `FixtureRuleException`, `StrictFixtureJson`, `OpenApiConfig.PEOPLE_TAG`), the fixture path and the configuration key are left to the plan: FR-020 states the reuse requirement as behaviour ("reuse the components 013 and 017 built"), not as code.
- Open choices were settled with informed defaults and recorded in Assumptions, so no `[NEEDS CLARIFICATION]` marker was needed:
  - **Base path**: `/api/v1/deleted`, as the description gives it.
  - **No `id` or `per_id`**: the Swagger's `DeletedResponse` has four fields, so `personal_code` is the only identifier: it breaks ordering ties, names records in start-up failures and is the only field checked for clashes.
  - **`personal_code` compared as written** (EC-011), not as a number; the default dataset uses equal-length codes with no leading zero, so text and numeric order agree. Worth confirming in `/speckit-clarify`.
  - **Deleted people are separate from office holders and leavers** (FR-034, AC-010, AC-011), as 017 decided for leavers. The choice most worth confirming in `/speckit-clarify`.
  - **The clash check also runs at start-up** (FR-036), against the configured People and leavers datasets; the existing datasets and their checks are unchanged (FR-037).
  - **Size** 40 records (FR-031), from "about 40": one default page, with paging exercised through smaller `per_page` values.
- Constitution check at spec time: Principle I (the contract's fields and required flags followed exactly; undocumented statuses recorded as D-11), III (FR-020 reuses 013's and 017's components), IV (synthetic, coherent with 013 and 017, FR-030 to FR-037), V (no clock, FR-014), VI (parameters validated, nothing accepted and ignored), VII (no reference-data type named, FR-051), IX (shared error shape), X (fixture location configurable, FR-030), XIV (correlation IDs, FR-004), XV (bearer token, FR-003), XVII (Postman, FR-054), XVIII (OpenAPI, FR-053). No conflict found, so no amendment is proposed.
- Validated once after writing; every item passes.
- `/speckit-clarify` session 2026-12-22 confirmed three of the defaults above: deleted people are separate people (A), `personal_code` is compared as exact text (A), and the default dataset holds 40 records (A). Re-validated after the session; every item still passes.
