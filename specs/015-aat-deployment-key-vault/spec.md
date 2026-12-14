# Feature Specification: AAT Deployment with Key Vault Bearer Tokens

**Feature Branch**: `015-aat-deployment-key-vault`

**Created**: 2026-12-04

**Status**: Draft

**Input**: User description: "Implement deferred item DF-12: let ctam-jomockapi deploy to AAT (and later prod), with its bearer tokens coming from Azure Key Vault instead of being hard-coded. [...] Repo hmcts/ctam-shared-infrastructure has already created, for aat: key vault `ctam-aat` (resource group `ctam-aat`), user-assigned managed identity `ctam-aat-mi` with read access to that vault (for the CTAM apps on AKS through workload identity, through the `ctam` service account in cnp-flux-config), and access policies for jenkins-aat-mi and for preview Jenkins. The key vault is still empty. The bearer-token secret will be named `jomockapi-bearer-tokens` (comma-separated tokens, read into JO_SECURITY_BEARER_TOKENS); don't create it, list it as a manual step. [...] Make no changes in cnp-flux-config: write up what it needs. [...] Do NOT rename branches or change GitHub settings: give the exact commands and settings." (Full description: see the feature's `/speckit-specify` invocation; the elided parts are restated in the sections below.)

## Context

Feature 014 deploys every pull request to a short-lived **preview** copy, using a preview-only bearer token committed in `Jenkinsfile_CNP`. Other teams still have no stable, long-lived copy of the mock to call. That was deferred as **DF-12**: deploy to the shared environments, with each environment's tokens held in Azure Key Vault and never reusing preview's committed token.

The Azure side for AAT now exists, created outside this repository (`hmcts/ctam-shared-infrastructure`):

| What | Name |
|---|---|
| Key vault | `ctam-aat` (resource group `ctam-aat`), still empty |
| Bearer-token secret (to be added by hand) | `jomockapi-bearer-tokens`: one or more tokens, comma-separated |
| Managed identity for the CTAM apps on AKS | `ctam-aat-mi`, read access to `ctam-aat`, used through workload identity by the `ctam` service account |
| Pipeline access | Access policies for the AAT Jenkins identity (`jenkins-aat-mi`) and for preview Jenkins |
| Long-lived AAT address | `ctam-jomockapi-aat.service.core-compute-aat.internal` |

### How HMCTS deploys to AAT (behavioural reference)

Read on 2026-12-04 from the shared pipeline library (`Infrastructure@2.13.5`), the HMCTS `java` chart 6.1.1 and the local clone of `cnp-flux-config`. The plan must re-confirm these before relying on them.

- **Only `master` is a route to live.** The library treats a branch as the route to AAT and production only if it is named exactly `master`, and the Jenkins organisation configuration only discovers `master`, `PR-*` and a few fixed names, so a `main` branch gets neither the AAT path nor the nightly run. This repository's default branch is `main`.
- **What a `master` build does**: build and test, then install a temporary copy in AAT, run smoke and functional tests against it at the address the pipeline provides (`https://ctam-jomockapi-staging.aat.platform.hmcts.net`), remove it, publish the chart, and tag the image for production. The pipeline itself never installs anything in production.
- **The long-lived copies come from Flux.** A stable AAT copy (and later production) runs only when `cnp-flux-config` defines a release for it, which tracks the production-tagged images.
- **Every deployment, preview included, asks for Key Vault mounts.** The pipeline and Flux both switch the chart's Key Vault support on and name the environment, and preview is deployed as environment `aat`. So a vault declared in the chart's defaults would also be mounted in preview, from `ctam-aat`, unless preview opts out.
- **Secrets arrive as files, not environment variables.** The chart mounts each declared secret as a file in a per-vault directory (`/mnt/secrets/ctam/` here), named after the secret or its alias. The service must import that directory to see the value.
- **The pod's identity comes from the chart's defaults.** Pods run as the service account named after the namespace (`ctam`), labelled for workload identity. Flux gives that service account the managed identity's client id. The chart needs no identity setting of its own.
- **Pipeline-loaded vault secrets override the pipeline definition's own values** in every stage that loads them, including preview's. Loading the AAT token unconditionally would silently replace preview's token.

### Deferred Items

- **DF-12 (in progress, this feature)**: AAT from `master`, tokens from Key Vault.
- **DF-13 (open)**: production. The chart already resolves the vault per environment (`ctam-prod` in production), but production needs its own vault, secret, managed identity and Flux overlay, and a team decision that a production copy of a mock is wanted. Nothing in this feature deploys to production.

## Clarifications

### Session 2026-12-04

- Q: How should preview get its bearer token once AAT reads `ctam-aat`? → A: Keep 014's arrangement unchanged: the token defined in `Jenkinsfile_CNP`, set through the preview values. Preview does not mount the vault, and the pipeline loads vault secrets only on `master`. Reasons: preview needs no workload identity in the preview cluster, and a pull request's code, which runs in preview, never holds the AAT token. The cost is that one non-secret preview token stays committed, as accepted in 014.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - A stable AAT copy that accepts only the vault's token (Priority: P1)

A team integrating with E-Links points its AAT service at the mock's AAT address and calls it with a token issued by the CTAM team. The token is held only in Key Vault `ctam-aat`. The mock accepts it, and refuses the local development token and preview's token.

**Why this priority**: This is DF-12's purpose: a long-lived copy other services can call, secured by a secret that is not in the repository.

**Independent Test**: Once the secret and the Flux release exist, call the AAT address's health check (no token), then a protected route with the vault token (accepted), with `local-dev-token` (`401`) and with no token (`401`).

**Acceptance Scenarios**:

1. **Given** the secret `jomockapi-bearer-tokens` holds one or more comma-separated tokens in `ctam-aat`, **When** a copy is deployed to AAT, **Then** it accepts each of those tokens and no other.
2. **Given** an AAT copy, **When** a caller sends `local-dev-token`, `test-token` or the preview token, **Then** it is refused with `401`.
3. **Given** the CTAM team changes the secret's value, **When** the AAT copy is next restarted or redeployed, **Then** it accepts the new tokens. Rotation needs no repository change.

---

### User Story 2 - `master` builds deploy to AAT and test it with the same token (Priority: P1)

A change merged to `master` is built and checked, installed in AAT, and smoke- and functional-tested there by the pipeline, using the token the deployed copy reads from Key Vault. A failure stops the build before the image is tagged for production.

**Why this priority**: Without the pipeline's AAT stage, nothing proves a change works in AAT before Flux rolls it out.

**Independent Test**: Run the pipeline on `master` and check that the AAT deploy, smoke and functional stages pass, and that the token the tests sent was the vault's, not preview's.

**Acceptance Scenarios**:

1. **Given** a `master` build, **When** the pipeline deploys to AAT, **Then** the copy runs the image built by that run, at the address the pipeline provides, and reads its tokens from `ctam-aat`.
2. **Given** the AAT copy is up, **When** the smoke and functional tests run, **Then** they authenticate with the first token in the vault secret, the same value the copy accepts, and pass.
3. **Given** the AAT copy, **When** the smoke tests send `local-dev-token`, **Then** it is refused (as in preview).

---

### User Story 3 - Preview is unchanged (Priority: P2)

Pull requests keep deploying to preview exactly as in 014: the same committed preview token, no vault mount and no dependency on workload identity in the preview cluster.

**Why this priority**: Preview works today. AAT must not break it or make it depend on new outside setup (Clarifications 2026-12-04).

**Independent Test**: A pull-request build deploys to preview and its smoke and functional tests pass with the preview token. The rendered preview deployment has no vault volume.

**Acceptance Scenarios**:

1. **Given** a pull request, **When** the pipeline deploys to preview, **Then** the copy accepts the preview token from `Jenkinsfile_CNP`, refuses `local-dev-token`, and mounts no Key Vault.
2. **Given** a pull request, **When** the pipeline runs its stages, **Then** it reads nothing from any Key Vault.

---

### User Story 4 - The team can finish the rollout outside the repository (Priority: P3)

A CTAM team member gets an ordered checklist of everything outside this repository: add the secret, the `cnp-flux-config` changes (files and an example diff), switching the default branch to `master` (exact commands and settings), and how to check the first AAT deployment.

**Why this priority**: Most of the rollout happens outside this repository and can't be done by this feature. It must be documented precisely, or the first `master` build will fail or deploy something unsafe.

**Independent Test**: A team member who hasn't seen this feature follows the checklist from an empty vault to a healthy AAT copy without asking questions.

**Acceptance Scenarios**:

1. **Given** the checklist, **When** a team member follows it in order, **Then** each step names exactly what to change, where, and how to check it worked.
2. **Given** the repository after this feature, **When** someone searches it for the default-branch name, **Then** every current instruction, workflow and pipeline comment says `master`. Only historical records still say `main`: specs 001 to 014, and statements of past events such as CLAUDE.md's "001 … merged to `main`".

### Edge Cases

- **EC-001**: The secret `jomockapi-bearer-tokens` is missing from `ctam-aat`. The AAT copy never starts (its secret mount fails), the pipeline's AAT stage fails, and nothing falls back to `local-dev-token`.
- **EC-002**: The secret exists but is empty, blank, or contains an empty entry between commas. The service refuses to start (the existing rule that the token list must be non-empty and contain no blank token) and the pipeline fails.
- **EC-003**: The vault mount is absent in an environment that should have it, for example because the chart's vault declaration is switched off. The service refuses to start instead of falling back to `local-dev-token`.
- **EC-004**: The pod has no working identity (the Flux service account has no client id, or the identity has no vault access). The mount fails, the copy doesn't start, and the failure is visible in the pod's events. Nothing falls back.
- **EC-005**: The secret's value ends with a newline (as some tools write it). The trailing newline is not part of any token.
- **EC-006**: The secret holds several tokens. The service accepts each, and the deployed-copy tests use the first.
- **EC-007**: `master` contains 014's chart but not this feature's (for example, 014 merged and the branch renamed before 015 merges). An AAT deployment would then have no token source and would fall back to `local-dev-token`. The checklist orders the steps so the default branch becomes `master` only after this feature is merged.
- **EC-008**: The pipeline's vault access fails on `master`. The AAT stages fail. Preview is unaffected because it reads no vault.
- **EC-009**: Preview would mount `ctam-aat` by default, because the pipeline deploys preview as environment `aat` with vaults on. Preview's values must switch the mount off explicitly.

## Requirements *(mandatory)*

### Functional Requirements

**Deployment chart**

- **FR-001**: The chart's default values MUST declare Key Vault `ctam`, which resolves to `ctam-<environment>` (`ctam-aat` in AAT), with one secret, `jomockapi-bearer-tokens`. It MUST be mounted under an alias the service reads as `JO_SECURITY_BEARER_TOKENS`, so the existing `${JO_SECURITY_BEARER_TOKENS:local-dev-token}` placeholder resolves to the vault's value.
- **FR-002**: Every deployed copy that mounts the vault MUST import the mounted secrets directory as a mandatory configuration source. If the directory is missing, the service MUST refuse to start (EC-003).
- **FR-003**: No deployed copy, in any environment, MUST ever accept `local-dev-token`. Every way the vault token can be missing or unusable MUST stop the deployment (EC-001 to EC-004, EC-007).
- **FR-004**: The chart MUST rely on the HMCTS chart's workload-identity defaults (the namespace-named service account, labelled for workload identity). It MUST NOT use the deprecated per-pod identity binding.
- **FR-005**: An AAT values template MUST give the pipeline's AAT copy the image built by the run and the address the pipeline provides, as the preview template does. It MUST NOT carry any token.
- **FR-006**: The preview values MUST switch the vault mount off and keep 014's token source unchanged (Clarifications 2026-12-04). The mandatory import (FR-002) MUST NOT stop preview from starting.
- **FR-007**: The chart version MUST be raised.
- **FR-008**: The long-lived copy's default address (`ctam-jomockapi-<environment>.service.core-compute-<environment>.internal`) MUST stay as it is, so Flux's AAT copy is at `ctam-jomockapi-aat.service.core-compute-aat.internal` without an override.

**Pipeline**

- **FR-009**: On `master` only, `Jenkinsfile_CNP` MUST load `jomockapi-bearer-tokens` from vault `ctam-<environment>` into `TEST_BEARER_TOKEN` for the AAT deploy, smoke and functional stages. The tests and the deployed copy then share one value.
- **FR-010**: Pull-request builds MUST NOT load any vault secret. Preview keeps the token defined in `Jenkinsfile_CNP` (Clarifications 2026-12-04).
- **FR-011**: The comments in `Jenkinsfile_CNP` and `Jenkinsfile_nightly` MUST describe the new behaviour: AAT from `master`, the vault-held token, preview unchanged, the nightly run on `master`. They MUST no longer say that AAT is deferred or that no Key Vault is used.

**Default branch**

- **FR-012**: Every current reference in the repository to the default branch MUST say `master`: GitHub Actions triggers, Jenkinsfile comments, README, `CNP-ONBOARDING-PLAN.md` and `CLAUDE.md`. Historical records are left unchanged: specs 001 to 014, and statements of past events (such as CLAUDE.md's "merged to `main`" for 001).
- **FR-013**: The feature MUST NOT rename branches or change GitHub settings. It MUST document the exact commands and settings for the team to apply, and in what order relative to merging (EC-007).

**Documentation and safety**

- **FR-014**: `CNP-ONBOARDING-PLAN.md` MUST mark DF-12 in progress and record the AAT names: key vault `ctam-aat`, managed identity `ctam-aat-mi`, secret `jomockapi-bearer-tokens`, and the AAT addresses (Flux's long-lived copy and the pipeline's temporary copy).
- **FR-015**: The README MUST explain where each environment's token comes from, how to add or rotate the AAT secret, and how to check an AAT copy.
- **FR-016**: The feature MUST deliver an ordered checklist of the manual steps outside the repository:
  1. Add the secret to `ctam-aat`.
  2. Make the `cnp-flux-config` changes, with the files and an example diff.
  3. Switch the default branch to `master`.
  4. Check the first AAT deployment: Jenkins stages, the pod's secret mount and environment, and the health check.
- **FR-017**: No secret value MUST be committed anywhere: code, values, docs or examples. The only committed token is 014's preview token, which is unchanged.
- **FR-018**: The application's behaviour, endpoints, OpenAPI document and Postman artifacts MUST NOT change. The repository-level checks (build, every test suite, the chart rendering for preview and AAT) MUST pass.

### Key Entities

- **Vault bearer-token secret**: `jomockapi-bearer-tokens` in `ctam-<environment>`, holding one or more comma-separated tokens. It is the only token source for AAT (and later production).
- **Vault declaration**: the chart's statement of which vault and secret to mount, and the alias the service reads it under.
- **AAT values template**: the per-environment values the pipeline applies to its temporary AAT copy (image and address only).
- **Preview values**: 014's preview values, now also switching the vault mount off.
- **Manual rollout checklist**: the ordered steps outside the repository (FR-016).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In every AAT deployment, the copy accepts the vault's tokens and refuses `local-dev-token`, `test-token` and the preview token.
- **SC-002**: In each failure case (missing secret, empty secret, missing mount, no identity), the AAT copy doesn't start and the pipeline reports a failure. No case ends with a running copy that accepts `local-dev-token`.
- **SC-003**: Preview builds behave exactly as before: same token, no vault read, same tests passing.
- **SC-004**: Rotating the AAT token takes one change to the vault and one restart, with no commit.
- **SC-005**: A team member can go from an empty vault to a healthy AAT copy by following the checklist alone.
- **SC-006**: A search of the repository finds no secret value, and no current (non-historical) reference to `main` as the default branch.

## Assumptions

- The Azure resources described in Context exist and work as stated: `ctam-aat`, `ctam-aat-mi` with read access to it, and the pipeline access policies. This feature does not create or check them in Azure. The checklist says how to check them.
- `cnp-flux-config` will give the `ctam` service account in AAT the client id of `ctam-aat-mi` and a federated credential. The flux convention expects the identity in resource group `managed-identities-aat-rg`. If `ctam-aat-mi` lives elsewhere, the checklist flags it for the platform team.
- `ctam` is registered in the Jenkins team configuration and the repository is listed for deployment (014 prerequisites).
- The pipeline's AAT copy is temporary and is removed after its tests. The long-lived copy other teams call is Flux's, at the internal AAT address.
- Production (DF-13) is out of scope. A `master` build tags the image for production, but nothing deploys it until a Flux production overlay exists.
- The constitution (v1.13.0) needs no amendment. Tokens remain externally configured (Principle X), the only change is to deployment configuration, and no endpoint changes. The plan re-checks this.
- Out of scope: creating the secret; any change to `cnp-flux-config`, `cnp-jenkins-config` or Azure; renaming the branch; GitHub settings; production.
