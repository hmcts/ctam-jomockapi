# Rollout Checklist: AAT for ctam-jomockapi (manual steps outside this repository)

**Feature**: 015-aat-deployment-key-vault (FR-016) · **Date**: 2026-12-04

Follow the steps in order. The order matters:

- The pipeline's first `master` build installs a copy in AAT, so the secret and the AAT namespace and identity must exist **before** the branch is renamed (step 3).
- `master` must never contain 014 without 015 (spec EC-007).
- Flux's long-lived copy (step 4) needs an image and chart that only the first `master` build publishes.

None of these steps puts a token value in any repository.

**Worked example**: `service-api-marketplace` (product `apim`) went through the same steps. Its Flux files are in `cnp-flux-config` history at `acb069045b3^` (`git show acb069045b3^:apps/apim/base/kustomize.yaml`, …). Research R-11 lists where 015 deliberately differs.

---

## Step 0: Check the prerequisites (read-only)

```bash
az account set --subscription DCD-CNP-DEV      # the subscription holding ctam-aat (adjust if different)

az keyvault show --name ctam-aat --query '{name:name, rg:resourceGroup}' -o table

az identity list --query "[?name=='ctam-aat-mi'].{name:name, rg:resourceGroup, clientId:clientId}" -o table
```

- [ ] The vault `ctam-aat` exists.
- [ ] `ctam-aat-mi` exists. Note its **clientId** for step 2.
- [ ] `ctam-aat-mi` is in resource group **`managed-identities-aat-rg`**. Flux's shared workload-identity component expects it there (research R-9). If it's elsewhere, ask `#platops-help` before step 2.
- [ ] `ctam-aat-mi` and `jenkins-aat-mi` can read secrets in `ctam-aat`. That means "Get" on secrets for an access-policy vault, or "Key Vault Secrets User" for an RBAC vault:
  ```bash
  az keyvault show --name ctam-aat --query properties.enableRbacAuthorization
  az keyvault show --name ctam-aat --query "properties.accessPolicies[].{oid:objectId, secrets:permissions.secrets}" -o json
  ```
- [ ] `cnp-jenkins-config` has `ctam` in `team-config.yml` and `ctam-jomockapi` in `deployment-controls.yml` with `deployment-enabled: true`. Both were added for preview (014); check the `deployment-controls.yml` entry uses this name. The team-config entry still has TODO comments for the team name and Slack channel; fix those.

## Step 1: Add the bearer-token secret to `ctam-aat`

Choose one or more tokens. Each must be at least 32 random characters, and none may be `local-dev-token`, `test-token` or `ctam-preview-token`. Share them with calling teams through a secure channel, never in a repository, ticket or Slack.

```bash
# Generates a token without echoing it to the terminal history
TOKEN="$(openssl rand -base64 36 | tr -d '/+=' | cut -c1-40)"
az keyvault secret set --vault-name ctam-aat --name jomockapi-bearer-tokens --value "$TOKEN" -o none
unset TOKEN
```

- For several tokens, use one comma-separated value: `--value "tokenA,tokenB"`. The pipeline's tests use the first.
- [ ] Check it (shows the name and when it was created, not the value):
  ```bash
  az keyvault secret show --vault-name ctam-aat --name jomockapi-bearer-tokens --query '{name:name, updated:attributes.updated}'
  ```
- **Rotation, later**: run `az keyvault secret set` again, then restart the AAT copy with `kubectl -n ctam rollout restart deployment ctam-jomockapi-java`. A pod reads the mounted value at start-up.

## Step 2: `cnp-flux-config`, PR A: AAT namespace and workload identity (before the branch rename)

This comes back with what commit `7de0ef03d61` on branch `onboard-ctam-jomockapi` removed for preview, and adds AAT. Models: `transcribe` PR #48142, and `apim` (`git show acb069045b3^:apps/apim/base/kustomization.yaml` and `.../serviceaccount/aat.yaml`), which used the same shape.

Fill in:

- `<CLIENT_ID_OF_ctam-aat-mi>` from step 0.
- `<OBJECT_ID_OF_CTAM_AAD_GROUP>`: the team's Azure AD group, which gets non-prod pod access in AAT.
- `<ctam-github-team>`: the owning GitHub team.

```diff
--- /dev/null
+++ b/apps/ctam/base/kustomization.yaml
@@
+apiVersion: kustomize.config.k8s.io/v1beta1
+kind: Kustomization
+resources:
+  - ../../base
+  - ../../base/workload-identity
+namespace: ctam
```

```diff
--- a/apps/ctam/base/kustomize.yaml
+++ b/apps/ctam/base/kustomize.yaml
@@
     postBuild:
       substitute:
         NAMESPACE: "ctam"
+        WI_NAME: "ctam"
         TEAM_NOTIFICATION_CHANNEL: "ctam-builds"
+        TEAM_AAD_GROUP_ID: "<OBJECT_ID_OF_CTAM_AAD_GROUP>"
```

```diff
--- /dev/null
+++ b/apps/ctam/serviceaccount/aat.yaml
@@
+apiVersion: v1
+kind: ServiceAccount
+metadata:
+  name: ${NAMESPACE}
+  namespace: ${NAMESPACE}
+  annotations:
+    azure.workload.identity/client-id: "<CLIENT_ID_OF_ctam-aat-mi>"
+automountServiceAccountToken: false
```

```diff
--- /dev/null
+++ b/apps/ctam/aat/base/kustomization.yaml
@@
+apiVersion: kustomize.config.k8s.io/v1beta1
+kind: Kustomization
+resources:
+  - ../../base
+  - ../../../rbac/nonprod-role.yaml
+namespace: ctam
+patches:
+  - path: ../../serviceaccount/aat.yaml
```

```diff
--- a/clusters/aat/base/kustomization.yaml
+++ b/clusters/aat/base/kustomization.yaml
@@
   - ../../../apps/transcribe/base/kustomize.yaml
+  - ../../../apps/ctam/base/kustomize.yaml
```

```diff
--- a/CODEOWNERS
+++ b/CODEOWNERS
@@ ### Add new changes here
+### CTAM
+apps/ctam/ @hmcts/<ctam-github-team>
+
```

**Preview is unaffected.** `apps/ctam/preview/base/kustomization.yaml` keeps using `../../../base` with no workload identity, because preview reads no vault (015 Clarifications). Don't add the `serviceaccount/aat.yaml` patch there.

Check locally, then open the PR:

```bash
cd ../cnp-flux-config
kustomize build --load-restrictor LoadRestrictionsNone apps/ctam/aat/base
# expect: Namespace ctam, ServiceAccount ctam with the client-id annotation,
# FederatedIdentityCredential ctam-${WI_CLUSTER}-fic, UserAssignedIdentity ctam-aat-mi
# (variables are substituted by Flux at apply time)
```

- [ ] PR A merged, and the namespace is visible in AAT:
  ```bash
  kubectl --context cft-aat-00-aks -n ctam get sa ctam -o jsonpath='{.metadata.annotations}'
  ```
  It should show the `azure.workload.identity/client-id` annotation. Repeat for `cft-aat-01-aks`.

## Step 3: Merge to the default branch, then rename it to `master`

1. [ ] Merge PR #25 (014, base `main`).
2. [ ] Merge the 015 PR (base `main`). Check that `main` now contains `charts/ctam-jomockapi/values.aat.template.yaml` and `Jenkinsfile_CNP` with `loadVaultSecrets`.
3. [ ] Rename the branch. GitHub retargets open pull requests and redirects links. The repository ruleset `rule1-enforce-pr` targets `~DEFAULT_BRANCH`, so it follows the rename with no change.
   ```bash
   gh api -X POST repos/hmcts/ctam-jomockapi/branches/main/rename -f new_name=master
   gh api repos/hmcts/ctam-jomockapi --jq .default_branch      # expect: master
   ```
   Or in the web UI: **Settings → General → Default branch → ✎ (rename) → `master`**.
4. [ ] Every local clone:
   ```bash
   git branch -m main master
   git fetch origin
   git branch -u origin/master master
   git remote set-head origin -a
   ```
5. [ ] GitHub settings to check (this repository has no classic branch protection; one ruleset):
   - **Settings → Rules → Rulesets → `rule1-enforce-pr`**: target is "Default branch". Nothing to change.
   - Optional, recommended in plan 1.6: add required status checks to that ruleset. Use the CI job `build` and CodeQL `analyze`, and once it's reliable, `continuous-integration/jenkins/pr-merge`.
     ```bash
     gh api repos/hmcts/ctam-jomockapi/rulesets --jq '.[] | {id,name}'
     ```
     Then edit it in the UI under **Require status checks to pass**.
6. [ ] Jenkins: ask for **Scan Organization Now** on `HMCTS_a_to_c` (or wait for the periodic scan) to create `HMCTS_a_to_c/ctam-jomockapi`. Then, in `HMCTS_a_to_c/ctam-jomockapi`, use **Scan Repository Now** (or wait for the periodic scan). A `master` job appears and the nightly folder `HMCTS_a_to_c_Nightly` gets `ctam-jomockapi » master`. The `main` job disappears.
7. [ ] In a small pull request, remove `main` from the `push` triggers in `.github/workflows/ci.yml` and `.github/workflows/codeql.yml`, leaving `branches: [master]`. Until the rename both are listed, so pushes to `main` stay checked after 015 merges.

## Step 4: Check the first AAT build (Jenkins, `master`)

The rename triggers a `master` build. Expected stages:

Checkout → Build → Tests/checks → Security → Sonar → Docker build → **AKS deploy - aat** → **Smoke Test - AKS aat** → **Functional Test - aat** → Helm publish → Promote (tag `prod-<sha>-<ts>`). The library then removes the AAT test copy.

- [ ] Each AAT stage log shows the secret loaded from `https://ctam-aat.vault.azure.net/`. The value is masked.
- [ ] Smoke and functional pass against `https://ctam-jomockapi-staging.aat.platform.hmcts.net`.
- [ ] To look at the test copy while it exists, add `sleep`, or use **Replay** with an input step. Usually it's enough to check the long-lived copy in step 5.

**If AKS deploy - aat hangs or fails**, run:

```bash
kubectl --context cft-aat-00-aks -n ctam get pods
kubectl --context cft-aat-00-aks -n ctam describe pod <pod>
```

Then read the events:

| Event | Cause |
|---|---|
| `failed to get keyvault client` / `AADSTS70021` | Federated credential missing (step 2) |
| `SecretNotFound` | Step 1 not done |
| `usePodIdentity` in the SecretProviderClass | The `ctam` service account has no client-id annotation |

## Step 5: `cnp-flux-config`, PR B: the long-lived AAT copy (after step 4)

You need the `prod-` tag from step 4:

```bash
az acr repository show-tags -n hmctsprod --repository ctam/jomockapi --orderby time_desc --top 3 -o tsv
```

- [ ] Check that the chart was published to `hmcts/hmcts-charts`, path `stable/ctam-jomockapi`.

Models: `transcribe` PR #48254, `deed-poll-api`, and `apim` (`git show acb069045b3^:apps/apim/apim-marketplace/apim-marketplace.yaml`).

```diff
--- /dev/null
+++ b/apps/ctam/ctam-jomockapi/ctam-jomockapi.yaml
@@
+apiVersion: helm.toolkit.fluxcd.io/v2
+kind: HelmRelease
+metadata:
+  name: ctam-jomockapi
+spec:
+  releaseName: ctam-jomockapi
+  interval: 1m
+  values:
+    java:
+      image: hmctsprod.azurecr.io/ctam/jomockapi:prod-<sha>-<ts> # {"$imagepolicy": "flux-system:ctam-jomockapi"}
+  chart:
+    spec:
+      chart: ./stable/ctam-jomockapi
+      sourceRef:
+        kind: GitRepository
+        name: hmcts-charts
+        namespace: flux-system
+      interval: 1m
```

```diff
--- /dev/null
+++ b/apps/ctam/ctam-jomockapi/image-repo.yaml
@@
+apiVersion: image.toolkit.fluxcd.io/v1
+kind: ImageRepository
+metadata:
+  name: ctam-jomockapi
+  annotations:
+    hmcts.github.com/image-registry: hmctsprod
+spec:
+  image: hmctsprod.azurecr.io/ctam/jomockapi
```

```diff
--- /dev/null
+++ b/apps/ctam/ctam-jomockapi/image-policy.yaml
@@
+apiVersion: image.toolkit.fluxcd.io/v1
+kind: ImagePolicy
+metadata:
+  name: ctam-jomockapi
+spec:
+  imageRepositoryRef:
+    name: ctam-jomockapi
```

```diff
--- /dev/null
+++ b/apps/ctam/automation/kustomization.yaml
@@
+apiVersion: kustomize.config.k8s.io/v1beta1
+kind: Kustomization
+resources:
+  - ../ctam-jomockapi/image-repo.yaml
+  - ../ctam-jomockapi/image-policy.yaml
```

```diff
--- a/apps/flux-system/automation/kustomization.yaml
+++ b/apps/flux-system/automation/kustomization.yaml
@@
   - ../../transcribe/automation
+  - ../../ctam/automation
```

```diff
--- a/apps/ctam/aat/base/kustomization.yaml
+++ b/apps/ctam/aat/base/kustomization.yaml
@@
 resources:
   - ../../base
+  - ../../ctam-jomockapi/ctam-jomockapi.yaml
   - ../../../rbac/nonprod-role.yaml
 namespace: ctam
 patches:
   - path: ../../serviceaccount/aat.yaml
```

No `aat.yaml` patch is needed:

- The chart's `values.yaml` already gives the vault (`ctam-aat` through Flux's `global.environment: aat`, `global.enableKeyVaults: true`), the mandatory import and the host `ctam-jomockapi-aat.service.core-compute-aat.internal`.
- **Don't** override `java.keyVaults` in a patch unless you repeat the full secret list, because Helm replaces lists.
- **Never** set `JO_SECURITY_BEARER_TOKENS` in a Flux patch: an environment variable outranks the mounted file.

Optional: add `- ../../../base/slack-provider/aat` to the AAT overlay for Flux Slack alerts, as most teams do.

- [ ] PR B merged. Flux reports `kubectl -n ctam get hr ctam-jomockapi` as `Ready=True`.

## Step 6: Check the long-lived AAT copy

From an HMCTS network (VPN) or a pod in the cluster:

```bash
kubectl --context cft-aat-00-aks -n ctam get pods -l app.kubernetes.io/name=ctam-jomockapi-java
POD=$(kubectl --context cft-aat-00-aks -n ctam get pods -l app.kubernetes.io/name=ctam-jomockapi-java -o name | head -1)
```

**Secret mount and environment.** Run each and compare with the expected output:

| Command | Expect |
|---|---|
| `kubectl -n ctam get pod ${POD#pod/} -o jsonpath='{.spec.serviceAccountName}{"\n"}'` | `ctam` |
| `kubectl -n ctam get pod ${POD#pod/} -o jsonpath='{.metadata.labels.azure\.workload\.identity/use}{"\n"}'` | `true` |
| `kubectl -n ctam exec $POD -- ls /mnt/secrets/ctam/` | `JO_SECURITY_BEARER_TOKENS` |
| `kubectl -n ctam exec $POD -- printenv SPRING_CONFIG_IMPORT` | `configtree:/mnt/secrets/ctam/` |
| `kubectl -n ctam exec $POD -- printenv JO_SECURITY_BEARER_TOKENS` | nothing (must be unset) |
| `kubectl -n ctam get secretproviderclass` | `ctam-jomockapi-java-ctam` |

The container image is distroless, so `ls`, `printenv` and `exec` may not exist in it. If so, check with:

```bash
kubectl -n ctam get pod ${POD#pod/} -o jsonpath='{.spec.containers[0].env}'
kubectl -n ctam get pod ${POD#pod/} -o jsonpath='{.spec.volumes}'
```

The env list must show `SPRING_CONFIG_IMPORT` and no `JO_SECURITY_BEARER_TOKENS`. The volumes must show `vault-ctam`.

Never print the secret file's contents to a shared terminal or log.

**Health check and tokens:**

```bash
H=http://ctam-jomockapi-aat.service.core-compute-aat.internal
curl -s $H/health                                               # {"status":"UP"} (/api/v1/healthcheck was removed, 016 D-9)
curl -s -o /dev/null -w '%{http_code}\n' -H 'Authorization: Bearer local-dev-token' $H/api/v1/reference_data/genders   # 401
curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $AAT_TOKEN" $H/api/v1/reference_data/genders       # 200
```

`AAT_TOKEN` is read by you from the vault and is not stored anywhere.

- [ ] All checks pass. Update `CNP-ONBOARDING-PLAN.md` phases 4 to 7 and DF-12's status.

## Later: production (DF-13, not part of 015)

- vault `ctam-prod` with the same secret name
- `ctam-prod-mi` in `managed-identities-prod-rg`
- `apps/ctam/serviceaccount/prod.yaml`
- `apps/ctam/prod/base/kustomization.yaml`, shaped like transcribe's: no `nonprod-role`, `slack-provider/prod`
- the prod line in `clusters/prod/base/kustomization.yaml`

The chart needs no change: the vault resolves to `ctam-prod`.
