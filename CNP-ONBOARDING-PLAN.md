# CNP Onboarding Plan — ctam/jomockapi

Service: `ctam-jomockapi` (the E-Links API mock)
Product: `ctam` · Component: `jomockapi`
Design: `specs/014-jenkins-preview-deployment/` (preview) and `specs/015-aat-deployment-key-vault/` (AAT; DF-12 in progress)
Manual steps outside this repository, in order: `specs/015-aat-deployment-key-vault/rollout-checklist.md`

Status badges: ✅ Done · ⚠️ Check first · ○ To do · 🔄 In progress (DF-12, 015) · ⏸ Deferred (DF-13: production)

---

## Goal

Build every pull request on the HMCTS Cloud Native Platform (CNP) Jenkins and deploy it to the AKS **preview**
environment, where the pipeline runs `./gradlew smoke` and `./gradlew functional` against it. Deploy `master` to
**AAT** with bearer tokens from Key Vault (015):

- **Service**: the Spring Boot mock in the `ctam` Kubernetes namespace, one Helm release per pull request.
- **Bearer token, preview**: a preview-only token defined in `Jenkinsfile_CNP` and passed to the pod as
  `JO_SECURITY_BEARER_TOKENS`. Preview reads no Key Vault (014 amendment 2026-11-23, kept by 015).
- **Bearer token, AAT**: Key Vault `ctam-aat`, secret `jomockapi-bearer-tokens`, mounted at
  `/mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS` and imported mandatorily (`SPRING_CONFIG_IMPORT`). It is read by the
  pod through workload identity (`ctam-aat-mi`) and by the `master` pipeline for its tests.
- **Jenkins pipeline**: builds, tests, scans, pushes the image and deploys on every pull request (preview) and on
  `master` (temporary AAT copy); a nightly build on `master`.
- **Flux**: runs the long-lived AAT copy (`cnp-flux-config`, rollout checklist steps 2 and 5).

No database is needed. The Key Vault and managed identity are created by `hmcts/ctam-shared-infrastructure`, so this
repository has no Terraform (`infrastructure/`). GitHub Actions (`.github/workflows/`) stays the merge gate.

---

## Names Reference

Derived names follow the pattern `{product}-{component}` = `ctam-jomockapi`.

| What | Name |
|------|------|
| **GitHub repo** | `ctam-jomockapi` |
| **GitHub org URL** | `github.com/hmcts/ctam-jomockapi` |
| **GitHub topic** | `jenkins-cft-a-c` |
| **Default branch** | `master` (rename from `main` pending: rollout checklist step 3; the library and Jenkins organisation only treat `master` as the route to live) |
| **Jenkins product** | `ctam` |
| **Jenkins component** | `jomockapi` |
| **Jenkins job path** | `HMCTS_a_to_c/ctam-jomockapi` (created when the Jenkins organisation folder is next scanned) |
| **Jenkins library** | `Infrastructure@2.13.5` |
| **Kubernetes namespace** | `ctam` |
| **Helm release name** | `ctam-jomockapi` |
| **Helm chart** | `charts/ctam-jomockapi` (HMCTS `java` chart 6.1.1) |
| **Docker image** | `{registry}/ctam/jomockapi:{tag}`, registry set by the team configuration |
| **Docker base image** | `hmctsprod.azurecr.io/base/java:25-distroless` |
| **Preview bearer token** | `ctam-preview-token`, `env.TEST_BEARER_TOKEN` in `Jenkinsfile_CNP` (pull requests only), set as `JO_SECURITY_BEARER_TOKENS` by `values.preview.template.yaml` |
| **AAT key vault** | `ctam-aat` (resource group `ctam-aat`), from `hmcts/ctam-shared-infrastructure` |
| **AAT bearer-token secret** | `jomockapi-bearer-tokens` (comma-separated tokens; added by hand, rollout step 1) |
| **Secrets mount** | `/mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS`, imported by `SPRING_CONFIG_IMPORT=configtree:/mnt/secrets/ctam/` |
| **Managed identity (AAT)** | `ctam-aat-mi` (expected in `managed-identities-aat-rg`), bound to service account `ctam` through workload identity |
| **Jenkins vault access** | `jenkins-aat-mi` (AAT stages); preview Jenkins also has access but the pipeline doesn't use it |
| **AAT URL (Flux, long-lived)** | `http://ctam-jomockapi-aat.service.core-compute-aat.internal` |
| **AAT URL (pipeline test copy)** | `https://ctam-jomockapi-staging.aat.platform.hmcts.net` (removed after its tests) |
| **Flux HelmRelease** | `ctam-jomockapi` (`apps/ctam/ctam-jomockapi/`), chart `./stable/ctam-jomockapi` from `hmcts-charts` |
| **Internal ingress host** | `ctam-jomockapi-{env}.service.core-compute-{env}.internal` |
| **Preview URL** | `ctam-jomockapi-pr-{N}.preview.platform.hmcts.net` (the exact address is in the Jenkins log) |
| **Health check / probes** | Actuator: `/health/readiness`, `/health/liveness` (the chart's defaults); `/health` for the pipeline's check. `/api/v1/healthcheck` was removed (016 D-9) |
| **Application port** | `8080` |
| **Boot jar** | `build/libs/ctam-jomockapi.jar` |
| **Java package** | `uk.gov.hmcts.ctam.jo` |
| **Backstage component** | `ctam-jomockapi` (`catalog-info.yaml`) |
| **Owning team (GitHub, Backstage)** | `@hmcts/ctam` in `.github/CODEOWNERS`, `group:ctam` in `catalog-info.yaml` |
| **Slack contact** | `#ctam-builds` (Jenkins and Flux notifications) |

---

## Phase 1 — GitHub repository setup

| # | Step | Status | Notes |
|---|------|--------|-------|
| 1.1 | Repo exists at `github.com/hmcts/ctam-jomockapi` | ✅ Done | Public |
| 1.2 | GitHub topic `jenkins-cft-a-c` | ✅ Done | Lets the Jenkins organisation scan find the repo |
| 1.3 | `catalog-info.yaml` | ✅ Done | Owner `group:ctam` |
| 1.4 | `.github/` CODEOWNERS, renovate.json, PR and issue templates, stale.yml | ✅ Done | |
| 1.5 | Replace the owner placeholders in CODEOWNERS and `catalog-info.yaml` | ✅ Done | GitHub team `hmcts/ctam` |
| 1.6 | Branch protection on the default branch | ⚠️ Check first | Ruleset `rule1-enforce-pr` targets the default branch, so it follows the rename; add `ci.yml` and CodeQL as required checks (rollout step 3.5) |
| 1.8 | Rename the default branch `main` → `master` | ○ To do | Rollout step 3, only after 015 is merged (015 EC-007) |
| 1.7 | `SECURITY.md` | ✅ Done | |

---

## Phase 2 — Service repo: Jenkinsfiles, Dockerfile, Helm chart

| # | Step | Status | Notes |
|---|------|--------|-------|
| 2.1 | `Jenkinsfile_CNP` | ✅ Done | `withPipeline('java', 'ctam', 'jomockapi')`; preview token on pull requests; `loadVaultSecrets` from `ctam-${env}` on `master` only (015) |
| 2.2 | `Jenkinsfile_nightly` | ✅ Done | Weekdays ~07:00 on `master`: build, `check`, dependency check; never deploys |
| 2.3 | `settings.gradle` and the fixed boot jar name | ✅ Done | `rootProject.name = 'ctam-jomockapi'` |
| 2.4 | `Dockerfile` and whitelist `.dockerignore` | ✅ Done | Only the jar and `lib/applicationinsights.json` enter the image |
| 2.5 | `lib/applicationinsights.json` | ✅ Done | Role `ctam-jomockapi`, no connection string (App Insights not provisioned) |
| 2.6 | Chart `charts/ctam-jomockapi/` (`Chart.yaml`, `values.yaml`, `values.preview.template.yaml`, `templates/NOTES.txt`) | ✅ Done | Raise `version` in every PR that changes the chart |
| 2.7 | Gradle tasks `smoke` and `functional` against `TEST_URL` | ✅ Done | |
| 2.8 | Local Docker check | ✅ Done | Image built and run; 5 smoke and 718 functional tests passed against it |
| 2.9 | `values.aat.template.yaml` | ✅ Done | Image and address for the pipeline's AAT copy (015). `enableAksStagingDeployment()` isn't needed: nothing reads it in library 2.13.5 |
| 2.9a | Chart `keyVaults.ctam` + mandatory `SPRING_CONFIG_IMPORT`; preview `disableKeyVaults` | ✅ Done | Chart 0.0.4 (015) |
| 2.10 | Terraform (`infrastructure/`, `.terraform-version`), `Jenkinsfile_parameterized` | ⏸ Not needed | The vault and identity come from `hmcts/ctam-shared-infrastructure` |

---

## Phase 3 — cnp-jenkins-config

| # | Step | Status | PR target |
|---|------|--------|-----------|
| 3.1 | `ctam` team in `team-config.yml`: namespace `ctam`, AAD group, Slack channels, container registry | ⚠️ Check first | `cnp-jenkins-config` |
| 3.2 | `deployment-controls.yml` entry | ⚠️ Check | `ctam-jomockapi` with `deployment-enabled: true` (needed for AAT too). Check the entry uses this name |
| 3.3 | `terraform-infra-approvals/ctam-jomockapi.json` | ⏸ Deferred | Only if Terraform is added |

---

## Phase 4 — cnp-flux-config: namespace and workload identity

| # | Step | Status | Notes |
|---|------|--------|-------|
| 4.1 | `apps/ctam/` namespace kustomizations, including preview | ⚠️ Check first | The preview namespace must exist before the first deploy |
| 4.2 | Workload identity service account for `ctam` in preview | ⏸ Not needed | Preview reads no Key Vault (015 Clarifications) |
| 4.2a | AAT namespace + workload identity (`WI_NAME`, `serviceaccount/aat.yaml` with the `ctam-aat-mi` client id) | 🔄 To do | Flux PR A, rollout step 2, before the branch rename |
| 4.3 | `apps/ctam/ctam-jomockapi/` HelmRelease, image repository and policy, automation | 🔄 To do | Flux PR B, rollout step 5, after the first `master` build |

---

## Phase 5 — Azure

| # | Step | Status | Notes |
|---|------|--------|-------|
| 5.1 | Key Vault `ctam-aat` | ✅ Done | `hmcts/ctam-shared-infrastructure` (resource group `ctam-aat`) |
| 5.2 | Secret `jomockapi-bearer-tokens` | ○ To do | Rollout step 1 (manual; never committed) |
| 5.3 | Managed identity `ctam-aat-mi` with read access | ✅ Done | `hmcts/ctam-shared-infrastructure`; confirm it is in `managed-identities-aat-rg` (rollout step 0) |
| 5.4 | Jenkins access (`jenkins-aat-mi`, preview Jenkins) | ✅ Done | `hmcts/ctam-shared-infrastructure` |

---

## Phase 6 — First Jenkins run

| # | Step | Status | Notes |
|---|------|--------|-------|
| 6.1 | Jenkins organisation scan finds the repo | ✅ Done | Ask in `#platops-help` if it doesn't appear under `HMCTS_a_to_c` |
| 6.2 | First PR build | 🔄 In progress | PR #25: registry, Sonar and quality gate fixed; vault removed. Stages: Build → Test → Security → Docker build → Deploy (preview) → Smoke → Functional |
| 6.3 | Nightly run on `master` | ○ To do | Only after the rename: the nightly folder discovers only `master` |
| 6.4 | First `master` build: AKS deploy, smoke and functional on AAT | ○ To do | Rollout step 4 |

---

## Phase 7 — Verify deployment

| # | Step | Status | Command / URL |
|---|------|--------|---------------|
| 7.1 | Preview health check | ○ To do | `https://ctam-jomockapi-pr-{N}.preview.platform.hmcts.net/health` → `{"status":"UP"}` |
| 7.2 | Preview rejects `local-dev-token` | ○ To do | `401` (covered by `DeploymentSmokeTest`) |
| 7.3 | Keep a preview copy for manual testing | ○ To do | Label the PR `enable_keep_helm` |
| 7.4 | Jenkins check added to branch protection | ⏸ Optional | `continuous-integration/jenkins/pr-merge` |
| 7.5 | Flux AAT copy healthy | ○ To do | `kubectl -n ctam get hr ctam-jomockapi`; health check on the AAT URL (rollout step 6) |
| 7.6 | AAT copy mounts the vault and refuses `local-dev-token` | ○ To do | Pod has `vault-ctam`, `SPRING_CONFIG_IMPORT`, no `JO_SECURITY_BEARER_TOKENS` env; `401` for `local-dev-token` (rollout step 6) |

---

## Known gotchas

- **Rename order**: rename `main` to `master` only after 015 is merged and the secret and Flux namespace exist.
  `master` with 014's chart but not 015's would deploy to AAT with no token source (015 EC-007).
- **Probes**: since 016 the service has Actuator, so the chart's default probes (`/health/readiness`,
  `/health/liveness`) work and no probe path is overridden. `/api/v1/healthcheck` no longer exists (016 D-9).
- **The bearer-token secret is mandatory**: `SPRING_CONFIG_IMPORT` is deliberately not `optional:`, so a missing or
  empty secret stops start-up instead of falling back to `local-dev-token`. Preview overrides it with `optional:`.
- **Never set `JO_SECURITY_BEARER_TOKENS` in AAT** (values or Flux patch): an environment variable outranks the mounted
  file.
- **`helm template` shows `usePodIdentity: "true"`** in the SecretProviderClass offline. The chart looks up the `ctam`
  service account's client id only on a cluster.
- **Reference**: `service-api-marketplace` (product `apim`) did the same AAT onboarding. 015 research R-11 lists where
  ctam deliberately differs.
- **App Insights**: the agent logs "No connection string provided" at start-up and stays off. Expected.
- **OWASP in Jenkins**: `check` skips the scan when `JENKINS_URL` is set, because the Security stage runs it at the
  library's stricter any-CVE threshold.
- **Chart version**: the pipeline fails a PR that changes the chart without raising `Chart.yaml` `version`.
