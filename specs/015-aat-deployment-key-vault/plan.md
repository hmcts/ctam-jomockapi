# Implementation Plan: AAT Deployment with Key Vault Bearer Tokens

**Branch**: `015-aat-deployment-key-vault` | **Date**: 2026-12-04 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/015-aat-deployment-key-vault/spec.md`

## Summary

`master` builds should deploy to AAT, and AAT copies should read their bearer tokens from Key Vault `ctam-aat`, never falling back to `local-dev-token`. Preview stays exactly as in 014.

**Chart**:

- `values.yaml` declares vault `ctam` with secret `jomockapi-bearer-tokens`, aliased `JO_SECURITY_BEARER_TOKENS`. The chart mounts it at `/mnt/secrets/ctam/`.
- `values.yaml` also sets a **mandatory** `SPRING_CONFIG_IMPORT=configtree:/mnt/secrets/ctam/`, so the existing `${JO_SECURITY_BEARER_TOKENS:local-dev-token}` placeholder resolves from the file, and a missing mount stops start-up. A spike against the real jar confirmed this (research R-2).
- The preview values switch the mount off and make the import `optional:`, keeping 014's environment-variable token.
- A new `values.aat.template.yaml` gives the pipeline's AAT copy its image and host.

**Pipeline**: `Jenkinsfile_CNP` loads the vault secret into `TEST_BEARER_TOKEN` on `master` only, and keeps the preview token for pull requests.

**Branch and docs**: GitHub Actions triggers and all current docs move from `main` to `master`.

**Not in this repository**: the secret, the Flux changes, the branch rename and GitHub settings are manual. They are documented in `rollout-checklist.md`.

**No application code changes.** Two tests guard the configuration.

## Technical Context

**Language/Version**: Java 25, Spring Boot 4.1.1 (unchanged); Groovy (Jenkinsfile); YAML (Helm values, GitHub Actions)

**Primary Dependencies**: HMCTS `java` Helm chart 6.1.1 (library 2.3.1); `Infrastructure@2.13.5` Jenkins library. No new Gradle dependency: SnakeYAML is already on the test classpath.

**Storage**: N/A (Key Vault secret, mounted read-only by the Secrets Store CSI driver)

**Testing**: JUnit 5 in the existing `test` and `integrationTest` suites; manual `helm template` render (quickstart §3); Jenkins `master` build (rollout step 4)

**Target Platform**: AKS AAT (cluster `cft-aat-00/01`, namespace `ctam`), preview unchanged

**Project Type**: web service (deployment configuration only)

**Performance Goals**: N/A (start-up unchanged; reading the config tree costs one small file)

**Constraints**:

- Never fall back to `local-dev-token` in a deployed copy.
- Commit no secret values.
- Preview's behaviour is unchanged.
- Don't touch `cnp-flux-config`, Azure, branches or GitHub settings.

**Scale/Scope**:

- 4 chart files: `values.yaml`, `values.preview.template.yaml`, new `values.aat.template.yaml`, `Chart.yaml`
- 2 Jenkinsfiles
- 2 workflows
- 3 docs: `README.md`, `CNP-ONBOARDING-PLAN.md`, `CLAUDE.md`
- 2 new tests

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status |
|---|---|
| I. Contract fidelity | **Pass.** No API change. |
| II. Java Spring Boot architecture | **Pass.** No main-code change; no Actuator; probes unchanged. |
| III–IX (data, determinism, layering, generic reference data, validation, errors) | **Pass.** Untouched. `NoTypeSpecificCodeTest` is unaffected (no main source changes). |
| X. Configuration over hard-coding | **Pass.** Each environment's token source is chosen in deployment values; the application stays generic. |
| XI. Testability | **Pass.** `DeploymentValuesTest` and `ConfigTreeBearerTokensIntegrationTest` (research R-8) cover the new behaviour. The Helm render and the Jenkins and AAT checks are documented manual steps, because they need registry or cluster access CI doesn't have. |
| XII. Simplicity | **Pass.** Uses the chart's built-in vault mount and Spring's built-in config tree, with no new code. |
| XIII. Automated quality gates | **Pass.** `check` and every suite are unchanged. CI and CodeQL push triggers cover `main` and `master` until the rename, then `master` only; pull-request triggers are unchanged. |
| XIV. Correlation IDs / logging | **Pass.** Untouched. |
| XV. Security | **Pass.** AAT tokens live only in Key Vault. The mandatory import plus `SecurityProperties` prevent any fallback. Pull-request code never receives the AAT token. No secrets are committed. |
| XVI. Dependencies | **Pass.** None added, and the lockfile is unchanged. |
| XVII. Postman | **Pass.** No endpoint change. A preview Postman environment exists; no AAT environment is added, because the AAT token must not be committed. The README explains how to pass `baseUrl` and `bearerToken` with `--env-var`. |
| XVIII. OpenAPI | **Pass.** No endpoint change. |

**Post-design re-check (after Phase 1)**: Still passes. The design adds no dependency, layer or main-code change, and needs no constitution amendment.

## Project Structure

### Documentation (this feature)

```text
specs/015-aat-deployment-key-vault/
├── spec.md
├── plan.md                 # this file
├── research.md             # R-1…R-10
├── data-model.md           # configuration entities and their rules
├── quickstart.md           # repository, jar and Helm checks
├── rollout-checklist.md    # ordered manual steps outside the repository (FR-016)
├── contracts/
│   └── deployment-interface.md
├── checklists/
│   └── requirements.md
└── tasks.md                # /speckit-tasks
```

### Source Code (repository root)

```text
charts/ctam-jomockapi/
├── Chart.yaml                       # version 0.0.3 → 0.0.4
├── values.yaml                      # + keyVaults.ctam, + SPRING_CONFIG_IMPORT (mandatory)
├── values.preview.template.yaml     # + disableKeyVaults, + optional import; token unchanged
└── values.aat.template.yaml         # NEW: image, ingressHost
Jenkinsfile_CNP                      # vault token on master; preview token on PRs; comments
Jenkinsfile_nightly                  # comments: master
.github/workflows/ci.yml             # push: [main, master] until the rename
.github/workflows/codeql.yml         # push: [main, master] until the rename
src/test/java/uk/gov/hmcts/ctam/jo/config/DeploymentValuesTest.java                       # NEW
src/integrationTest/java/uk/gov/hmcts/ctam/jo/ConfigTreeBearerTokensIntegrationTest.java          # NEW
README.md, CNP-ONBOARDING-PLAN.md, CLAUDE.md                                               # docs
```

**Structure Decision**: the existing single-project layout. The unit test goes in the `config` package next to `SecurityProperties`' tests; the integration test sits flat in the `jo` package, like every existing integration test. Research R-11 compares the design with `service-api-marketplace`.

## Complexity Tracking

No constitution violations.
