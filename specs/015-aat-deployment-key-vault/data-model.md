# Data Model: AAT Deployment with Key Vault Bearer Tokens

**Feature**: 015-aat-deployment-key-vault · **Date**: 2026-12-04

This feature has no application data. Its "entities" are pieces of deployment configuration. This page states each one's fields and rules. `DeploymentValuesTest` (research R-8) checks the rules marked ✔.

## 1. Vault bearer-token secret (outside the repository)

| Field | Value | Rule |
|---|---|---|
| Vault | `ctam-<environment>`: `ctam-aat` now, `ctam-prod` later (DF-13) | Created by ctam-shared-infrastructure |
| Name | `jomockapi-bearer-tokens` | Azure secret names allow only letters, digits and `-` |
| Value | One or more tokens, comma-separated | Non-empty, no blank entry (otherwise `SecurityProperties` refuses to start). A trailing newline is trimmed. Never `local-dev-token`, `test-token` or `ctam-preview-token`. Never committed. |
| Readers | `ctam-aat-mi` (pods, through workload identity), `jenkins-aat-mi` (pipeline AAT stages) | Read access only |

**Lifecycle**: added by hand (rollout step 1). Rotated by setting a new version and restarting the pods. Never read by pull-request builds.

## 2. Vault declaration (`charts/ctam-jomockapi/values.yaml`, `java.keyVaults`)

| Field | Value | Rule |
|---|---|---|
| Vault key | `ctam` | ✔ Exactly one vault. The environment suffix is added by the chart (no `excludeEnvironmentSuffix`). |
| `secrets[0].name` | `jomockapi-bearer-tokens` | ✔ |
| `secrets[0].alias` | `JO_SECURITY_BEARER_TOKENS` | ✔ The file name under the mount, so the property name the placeholder reads |
| Mount path | `/mnt/secrets/ctam/` (chart default) | ✔ Must equal the path in `SPRING_CONFIG_IMPORT` |

## 3. Mandatory secrets import (`values.yaml`, `java.environment.SPRING_CONFIG_IMPORT`)

| Field | Value | Rule |
|---|---|---|
| Value | `configtree:/mnt/secrets/ctam/` | ✔ No `optional:` prefix. ✔ The path is `/mnt/secrets/<vault key>/`. |
| Token variable | not set in `values.yaml` | ✔ `JO_SECURITY_BEARER_TOKENS` is absent: an environment variable would outrank the file (research R-2) |
| Identity | chart defaults | ✔ No `aadIdentityName` |

## 4. Preview values (`values.preview.template.yaml`)

| Field | Value | Rule |
|---|---|---|
| `java.disableKeyVaults` | `true` | ✔ |
| `java.environment.JO_SECURITY_BEARER_TOKENS` | `"${TEST_BEARER_TOKEN}"` | ✔ Unchanged from 014. Quoted, so a missing token renders `""`. |
| `java.environment.SPRING_CONFIG_IMPORT` | `"optional:configtree:/mnt/secrets/ctam/"` | ✔ Starts with `optional:` |
| `java.image`, `java.ingressHost` | `${IMAGE_NAME}`, `${SERVICE_FQDN}` | Unchanged |

## 5. AAT values template (`values.aat.template.yaml`, new)

| Field | Value | Rule |
|---|---|---|
| `java.image` | `${IMAGE_NAME}` | ✔ |
| `java.ingressHost` | `${SERVICE_FQDN}` | ✔ |
| Anything else | none | ✔ No token, no `disableKeyVaults`, no import override |

## 6. Pipeline token (`Jenkinsfile_CNP`)

| Branch | `TEST_BEARER_TOKEN` source | Vault read |
|---|---|---|
| `PR-*` (preview) | `'ctam-preview-token'`, set in the Jenkinsfile | none |
| `master` (AAT) | `ctam-aat` / `jomockapi-bearer-tokens`, loaded for the deploy, smoke and functional stages | `ctam-${env}` → `ctam-aat` |
| anything else | not set | none (the library does nothing on other branches) |

## 7. Chart version

`Chart.yaml` `version` goes from `0.0.3` to `0.0.4`.
