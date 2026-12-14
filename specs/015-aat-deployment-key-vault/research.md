# Research: AAT Deployment with Key Vault Bearer Tokens

**Feature**: 015-aat-deployment-key-vault · **Date**: 2026-12-04

Sources read on 2026-12-04:

- the HMCTS `java` chart 6.1.1 and its `library` 2.3.1 dependency, pulled from `oci://hmctsprod.azurecr.io/helm`
- `hmcts/cnp-jenkins-library` at tag `2.13.5`
- `hmcts/cnp-jenkins-config` (default branch)
- the local clone `../cnp-flux-config` (branch `onboard-ctam-jomockapi2`, read only)
- a spike that ran the built jar (`build/libs/ctam-jomockapi.jar`, Java 25) against a fake secrets directory

## R-1 How the chart mounts a Key Vault secret

**Decision**: In `values.yaml` under `java:`, add:

```yaml
keyVaults:
  ctam:
    secrets:
      - name: jomockapi-bearer-tokens
        alias: JO_SECURITY_BEARER_TOKENS
```

**Findings** (library `templates/v2/_secretproviderclass.tpl`, `_secretcsivolumes.tpl`):

- The chart renders a vault only when all three hold: `keyVaults` is set, `global.enableKeyVaults` is true, and `disableKeyVaults` is false.
- `keyVaults` is a map from vault base name to `{secrets, certs, excludeEnvironmentSuffix, mountPath, disabled}`.
- The vault name is `<key>-<global.environment>` unless `excludeEnvironmentSuffix` is set, so `ctam` becomes `ctam-aat` in AAT (and `ctam-prod` in production).
- Each secret entry is either a plain name or `{name, alias}`. The alias becomes `objectAlias`, the file name under the mount.
- The mount path defaults to `/mnt/secrets/<key>/`, so the secret appears at `/mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS`.
- The chart creates a `SecretProviderClass` named `<release>-java-ctam` (for Flux, `ctam-jomockapi-java-ctam`), a CSI volume `vault-ctam` and a read-only volume mount.

**Alternatives rejected**:

- **Alias `jo.security.bearer-tokens`** (014's original R-7). It also works, because the imported property overrides `application.yml`'s value. But the user asked for an alias read as `JO_SECURITY_BEARER_TOKENS`, which matches the name already used in preview, the README and the placeholder.
- **Secret name `jo-security-bearer-tokens`** (014 R-7). The secret is now named `jomockapi-bearer-tokens`, so one `ctam-<env>` vault can hold secrets for several CTAM components.

## R-2 How the service reads the mounted file, and why it can't fall back

**Decision**: In `values.yaml` under `java.environment`, set `SPRING_CONFIG_IMPORT: "configtree:/mnt/secrets/ctam/"`. Leave out `optional:` on purpose. No change to the application or to `application.yml`.

**Findings**: The spike ran the real jar with the variable set:

| Case | Setting | Result |
|---|---|---|
| Mounted | `configtree:<dir>/`, file holds `spike-a,spike-b\n` | `spike-a` 200, `spike-b` 200 (trailing newline trimmed), `local-dev-token` 401 |
| Directory missing | `configtree:<missing>/` | `APPLICATION FAILED TO START`: "Config data resource 'config tree [...]' ... does not exist ... or prefix it with 'optional:'" |
| Empty file | `configtree:<dir>/` | Fails to start: `jo.security.bearer-tokens must contain at least one non-blank token` (`SecurityProperties`) |
| Preview arrangement | `optional:configtree:<missing>/` plus `JO_SECURITY_BEARER_TOKENS=preview-x` | `preview-x` 200, `local-dev-token` 401 |
| Variable and file both set | `configtree:<dir>/` plus `JO_SECURITY_BEARER_TOKENS=preview-x` | The variable wins (`preview-x` 200, file tokens 401) |

- The placeholder `${JO_SECURITY_BEARER_TOKENS:local-dev-token}` resolves against every property source. The config tree adds a property named exactly `JO_SECURITY_BEARER_TOKENS`, so the default is never used while the file exists.
- How each failure case is covered:
  - EC-001, missing secret: the CSI mount fails and the pod never starts.
  - EC-002, empty or blank secret: `SecurityProperties` refuses to start.
  - EC-003, missing mount: the mandatory import fails.
  - EC-004, no identity: the CSI mount fails.
  - EC-005, trailing newline: trimmed by the config tree.
- **Consequence of the last row**: no environment's values may set `JO_SECURITY_BEARER_TOKENS` where the vault is meant to be the source. Only preview sets it. `DeploymentValuesTest` enforces this (R-8).
- The same file covers production later: `ctam-prod` mounts at the same path.

**Alternatives rejected**:

- **`spring.config.import: optional:configtree:/mnt/secrets/ctam/` in `application.yml`**, the common HMCTS template. With `optional:`, a deployment without the mount silently falls back to `local-dev-token`, which breaks FR-003.
- **A non-optional import in `application.yml`**: breaks `./start.sh` and every in-process test.
- **Removing the `local-dev-token` default and adding a `local` profile**: changes local development, every earlier quickstart and Postman's local setup, for no gain over a deployment-only import.

## R-3 Pod identity

**Decision**: Set no identity values. Leave out `aadIdentityName`, which the library deprecates ("`aadIdentityName` is deprecated, please remove it" in `NOTES.txt`), and don't set `useWorkloadIdentity` or `saEnabled`.

**Findings**: The java chart's defaults are `saEnabled: true` and `useWorkloadIdentity: true`:

- The pod template sets `serviceAccountName: {{ .Release.Namespace }}`, which is `ctam`, and the label `azure.workload.identity/use: "true"`.
- At install time the `SecretProviderClass` looks up the `ctam` service account and copies its `azure.workload.identity/client-id` annotation into `clientID`.
- If it finds none, it renders `usePodIdentity: "true"`, which is the legacy path and fails on the current clusters.
- `helm template` can't do the lookup, so its offline output always shows `usePodIdentity: "true"`. That is expected and is not a fault in the chart.
- In AAT, `cnp-flux-config` must annotate the `ctam` service account with the client id of `ctam-aat-mi` and create the federated credential (rollout checklist step 2a).

## R-4 Preview keeps 014's token and mounts nothing

**Decision** (spec Clarifications 2026-12-04): in `values.preview.template.yaml` under `java:`:

- `disableKeyVaults: true`
- keep `JO_SECURITY_BEARER_TOKENS: "${TEST_BEARER_TOKEN}"` unchanged
- override `SPRING_CONFIG_IMPORT: "optional:configtree:/mnt/secrets/ctam/"`

**Findings**:

- The pipeline installs preview with `--set global.environment=aat --set global.enableKeyVaults=true` (`vars/helmInstall.groovy` 103-121, `nonProdName` is `aat`). Without `disableKeyVaults`, preview pods would mount `ctam-aat` through a preview-cluster identity that doesn't exist (`cnp-flux-config`'s ctam preview overlay has no workload identity since commit 7de0ef03d61), and they would never start.
- With the mount off, the mandatory import from `values.yaml` would stop preview from starting, so preview overrides it with `optional:`. Preview's token comes from the environment variable, which outranks the config tree anyway (R-2).
- EC-003 for preview is unchanged from 014. If `TEST_BEARER_TOKEN` is missing, `envsubst` renders `""` and `SecurityProperties` refuses to start.

**Alternative rejected**: preview reads `ctam-aat` (the library's default pairing). This needs a preview-cluster service account bound to `ctam-aat-mi` and per-cluster federated credentials, and a pull request's code would run holding the real AAT token. The user chose to keep 014's arrangement.

## R-5 AAT values template

**Decision**: Add `charts/ctam-jomockapi/values.aat.template.yaml`:

```yaml
java:
  image: ${IMAGE_NAME}
  ingressHost: ${SERVICE_FQDN}
```

It carries no token and no `disableKeyVaults`.

**Findings**:

- The library doesn't pass the image or host with `--set`. It runs `envsubst` on `values.<environment>.template.yaml` with `IMAGE_NAME` and `SERVICE_FQDN` set (`helmInstall.groovy` 44-82).
- Without the template, a `master` build would install `hmctsprod.azurecr.io/ctam/jomockapi:latest` at the internal host. The post-deploy check at `https://${SERVICE_FQDN}/health` would then fail.
- `SERVICE_FQDN` for the pipeline's AAT copy is `ctam-jomockapi-staging.aat.platform.hmcts.net` (`private-dns-config.yml` zone `aat.platform.hmcts.net`).
- The long-lived Flux copy doesn't use this template. It takes `values.yaml`'s `ingressHost`, which is `ctam-jomockapi-aat.service.core-compute-aat.internal` (FR-008).

## R-6 Pipeline: vault token on `master` only

**Decision**: In `Jenkinsfile_CNP`:

```groovy
def secrets = ['ctam-${env}': [secret('jomockapi-bearer-tokens', 'TEST_BEARER_TOKEN')]]

static LinkedHashMap<String, Object> secret(String secretName, String envVar) {
  [$class: 'AzureKeyVaultSecret', secretType: 'Secret', name: secretName, version: '', envVariable: envVar]
}

if (env.BRANCH_NAME != 'master') {
  env.TEST_BEARER_TOKEN = 'ctam-preview-token'
}

withPipeline(type, product, component) {
  if (env.BRANCH_NAME == 'master') {
    loadVaultSecrets(secrets)
  }
}
```

**Findings**:

- `loadVaultSecrets` stores the map (`AppPipelineDsl.groovy` 17-19).
- `${env}` is substituted per stage through `vaultEnvironmentOverrides` (default `['preview':'aat','dev':'stg']`), which is why the key needs single quotes (README).
- The library has no `secret(...)` helper. The README tells each Jenkinsfile to define it.
- Secrets are loaded for the AKS deploy, smoke and functional stages (`sectionDeployToAKS.groovy` 32, 146) and nightly tests. Inside those stages they override a global `env` value.
- **Pull requests:** loading unconditionally would replace preview's token in preview stages. That's why the load sits behind the `master` check (FR-010).
- **`master`:** the preview token is deliberately not set. If the vault load were ever skipped, the tests would fail at once ("TEST_BEARER_TOKEN is missing", 014 FR-003) instead of silently sending preview's token.
- The tests use the first comma-separated token (014 `TestTarget`), which covers EC-006.
- Access: the AAT agent reads the vault as `jenkins-aat-mi` through `az keyvault secret show` (`withTeamSecrets.groovy` 59-94). ctam-shared-infrastructure has granted it.

**Alternatives rejected**:

- `overrideVaultEnvironments`: not needed, since pull requests load nothing.
- `disableSmokeTestSecrets()`: the smoke tests need the token.

## R-7 Default branch `main` → `master`

**Findings**:

- The library's `ProjectBranch.isMaster()` is `branchName == 'master'`.
- The CFT Jenkins organisation job (`cnp-jenkins-config` `jobdsl/organisations-beta.groovy`) only discovers `master demo PR-* perftest ithc preview`, and the nightly folder only `master nightly-dev`.
- On `main`, then, Jenkins neither deploys nor runs the nightly job (014 assumed the nightly job ran on `main`; it can't).

References found in the repository on 2026-12-04, and the decision for each:

| Where | Reference | Decision |
|---|---|---|
| `.github/workflows/ci.yml` | `push: branches: [main]` | `[main, master]` until the rename, then `[master]` (rollout step 3.7) |
| `.github/workflows/codeql.yml` | `push: branches: [main]` | `[main, master]` until the rename, then `[master]` (rollout step 3.7) |
| `Jenkinsfile_CNP` | header comment, "default branch is `main`, where Jenkins does nothing" | Rewrite (FR-011) |
| `Jenkinsfile_nightly` | "runs on `main` every weekday" | `master` |
| `README.md` | "Branches" section (lines ~371-376) | Rewrite for `master` |
| `CNP-ONBOARDING-PLAN.md` | names table, 1.6, 2.2, 6.3, Known gotchas | `master` |
| `CLAUDE.md` | 014 entry ("on `main`") and the 001 entry ("merged to `main`") | 014 entry describes the new state; 001's "merged to `main`" is history and stays |
| `.github/CODEOWNERS`, `renovate.json`, `stale.yml`, `catalog-info.yaml` | none | No change |
| `.specify/memory/constitution.md` | "the main build pipeline", "the main branch" (generic) | No change: generic wording, not a branch name; no amendment |
| specs 001–014 | historical records | No change (FR-012) |

GitHub settings, read with `gh api` on 2026-12-04:

- Default branch is `main`.
- No classic branch protection.
- One repository ruleset, `rule1-enforce-pr` (deletion, non_fast_forward, pull_request), which targets `~DEFAULT_BRANCH`, so it follows a rename with no change.
- One open pull request, #25 (014), with base `main`. GitHub's branch rename retargets open pull requests automatically.

**Ordering** (EC-007): `master` must never contain 014 without 015, because 014's chart has no AAT token source. The rollout checklist therefore:

1. adds the secret and the Flux namespace and identity;
2. merges 015;
3. then renames the branch.

## R-8 Automated checks for the deployment configuration (Principle XI)

**Decision**: Add two tests, with no new dependency:

- **`src/test/.../config/DeploymentValuesTest`** (unit suite). It parses the three chart values files with SnakeYAML, which is already on the test classpath through Spring Boot, and checks:
  - `values.yaml` declares vault `ctam` with secret `jomockapi-bearer-tokens` and alias `JO_SECURITY_BEARER_TOKENS`;
  - `SPRING_CONFIG_IMPORT` is exactly `configtree:/mnt/secrets/ctam/` (no `optional:`) and names the declared vault's mount;
  - `values.yaml` doesn't set `JO_SECURITY_BEARER_TOKENS` or `aadIdentityName`;
  - the preview template has `disableKeyVaults: true`, the quoted `${TEST_BEARER_TOKEN}` and an `optional:` import;
  - the AAT template sets only `image` and `ingressHost`.
- **`src/integrationTest/.../jo/ConfigTreeBearerTokensIntegrationTest`** (flat, like every existing integration test). It starts the application with `--spring.config.import=configtree:<temp dir>/`:
  - a file holding two tokens plus a newline gives exactly those two tokens;
  - a missing directory stops start-up;
  - an empty file stops start-up.

  This turns the R-2 spike into a regression test.

**Not automated**: `helm template` (it needs `helm` and a login to the HMCTS registry, which CI doesn't have). It is a manual check in `quickstart.md`, and the pipeline's own lint and template run on every pull request.

## R-9 Flux (`cnp-flux-config`) needs — written up, not changed

Read from `../cnp-flux-config` with `transcribe` and `deed-poll` as models (they were onboarded in September–October 2026, in two PRs: #48142 for the namespace and identity, #48254 for the apps). Existing ctam files on branch `onboard-ctam-jomockapi2`:

- `apps/ctam/base/kustomize.yaml`
- `apps/ctam/preview/base/kustomization.yaml`
- `clusters/preview/base/kustomization.yaml:69`

Commit 7de0ef03d61 removed the workload-identity pieces that AAT needs.

**Two Flux PRs, because of an ordering constraint**:

- **Flux PR A (before the branch rename)**: create the AAT namespace with the workload-identity service account. The pipeline's first AAT install needs both.
- **Flux PR B (after the first `master` build)**: add the HelmRelease and image automation. CI there (`tests/flux-v2-image-automation.sh`) requires a real `prod-<sha>-<ts>` image tag, and a chart published to `hmcts-charts` `stable/ctam-jomockapi`. The library's "Publish Helm chart" stage on `master` publishes it (`helmPublish.groovy`, `publishToGitIfNotExists`).

**Identity location**: the shared `apps/base/workload-identity` component expects the identity `${WI_NAME}-${WI_ENVIRONMENT}-mi` in resource group `managed-identities-aat-rg` (an `UserAssignedIdentity` with `reconcile-policy: skip`). The checklist asks to confirm that `ctam-aat-mi` is there. If ctam-shared-infrastructure created it elsewhere, the federated credential won't reconcile, and the platform team must advise.

The files and an example diff are in `rollout-checklist.md`.

## R-10 Constitution impact (v1.13.0)

No conflict, no amendment.

- **II**: no Actuator. Probes are unchanged.
- **X**: tokens stay external configuration. The environment-specific source is chosen in deployment values, never in code.
- **XI**: R-8's two tests cover the new behaviour.
- **XIII**: every gate is unchanged. CI's push trigger follows the default branch.
- **XV**: deployed copies still refuse `local-dev-token`, the health checks stay the only unauthenticated routes, and secrets come from Key Vault.
- **XVII, XVIII**: no endpoint changes, so Postman and OpenAPI are unchanged.

The constitution's "main build pipeline" wording is generic and needs no change.

## R-11 Reference: `service-api-marketplace` (product `apim`)

Read on 2026-12-04 from the local clone `../service-api-marketplace` (branch `master`, head `671b93d`) and from `cnp-flux-config` history. The apim Flux files are taken from `acb069045b3^`, because the product was removed in `25e0b52041c` on 2026-11-02.

apim is an HMCTS Java service that deployed to AAT from `master` with Key Vault secrets and workload identity.

**What it confirms**:

| Point | apim | 015 |
|---|---|---|
| Default branch | `master`; CI and CodeQL on `master`; plan item 1.3 "Branch protection on `master`" | Same after the rename (R-7) |
| Pipeline AAT copy address | `apim-marketplace-staging.aat.platform.hmcts.net`, health check at `/health` (its plan 7.2) | `ctam-jomockapi-staging.aat.platform.hmcts.net` (R-5) |
| AAT values template | `values.aat.template.yaml` with `image: ${IMAGE_NAME}` | Same (R-5) |
| Vault naming | key `apim` resolves to `apim-<env>` | key `ctam` resolves to `ctam-<env>` (R-1) |
| Secret aliases | upper-case aliases (`POSTGRES_USER`, …) read by the config tree | `JO_SECURITY_BEARER_TOKENS` (R-1) |
| Managed identity | `apim-aat-mi` in `managed-identities-aat-rg` (its names table) | `ctam-aat-mi`, same resource group expected (R-9) |
| Flux namespace | `apps/apim/base/kustomize.yaml` with `WI_NAME`, `TEAM_AAD_GROUP_ID`; `base/kustomization.yaml` includes `../../base/workload-identity` | Same shape (rollout step 2) |
| Flux service account | `apps/apim/serviceaccount/aat.yaml` with the client id and `automountServiceAccountToken: false` | Same (rollout step 2) |
| Flux AAT overlay | `apps/apim/aat/base/kustomization.yaml`: `../../base`, `nonprod-role`, patches `serviceaccount/aat.yaml` and `apim-marketplace/aat.yaml` | Same (rollout steps 2 and 5) |
| Flux HelmRelease | chart `./stable/apim-marketplace` from GitRepository `hmcts-charts`, image `prod-<sha>-<ts>` with an `$imagepolicy` marker | Same (rollout step 5) |

**Where 015 deliberately differs**:

1. **Vault declaration placement.**
   - apim repeated the full `keyVaults` list in `values.aat.template.yaml`, in `values.preview.template.yaml` and in the Flux `aat.yaml` patch. Its `values.yaml` kept the block commented out "so sbox can use apim-sbox".
   - 015 declares it once, in `values.yaml`, because the user asked for that. Preview opts out with `disableKeyVaults`, and Flux needs no `keyVaults` patch.
   - One list instead of three means nothing can drift. Helm replaces lists, so apim's patches had to repeat every secret.
2. **Preview reads no vault.** apim's preview template mounted `apim-aat`, and its Flux preview overlay had workload identity. 015 keeps preview on the committed token (spec Clarifications).
3. **Import is mandatory.**
   - apim's `application.yaml` has `spring.config.import: "optional:configtree:/mnt/secrets/apim/,optional:configtree:/mnt/secrets/apim-sbox/"`. That's acceptable for database settings, which fail loudly when missing.
   - For bearer tokens, `optional:` would silently fall back to `local-dev-token`, so 015 makes the import mandatory through the chart (R-2).
4. **`aadIdentityName`.** apim sets `aadIdentityName: apim` on java chart 5.3.0. 015 uses chart 6.1.1, whose library marks it deprecated and binds identity through the namespace service account instead (R-3).
5. **`enableAksStagingDeployment()` / `disableLegacyDeployment()`.** apim calls both, with library 2.5.4. In 2.13.5 nothing reads either flag (they are dead code), so 015 leaves them out.
6. **Pipeline AAT host.** apim hard-codes `apim-marketplace-staging.aat.platform.hmcts.net`. 015 uses `${SERVICE_FQDN}`, which the library sets to the same host and keeps in step with the post-deploy check.
7. **Flux AAT host.**
   - apim's Flux `aat.yaml` set `ingressHost: apim-marketplace.aat.platform.hmcts.net`. A host on the platform domain also needs a private DNS record (`hmcts/azure-private-dns`).
   - 015 keeps the chart default `ctam-jomockapi-aat.service.core-compute-aat.internal`, as the user specified, so Flux needs no host patch. Moving to `ctam-jomockapi.aat.platform.hmcts.net` later is a Flux `aat.yaml` patch plus a DNS record.
8. **Image policy.** apim's `ImagePolicy` set its own `prod-` filter with `hmcts.github.com/prod-automated: disabled`. Newer teams such as transcribe rely on the shared default policy, which applies the same filter. Either works, and the checklist uses the shorter default form.
9. **Infrastructure.** apim created its vault with Terraform in `infrastructure/` and `Jenkinsfile_parameterized`. ctam's vault and identity come from `hmcts/ctam-shared-infrastructure`, so this repository still has no Terraform.
