# Contract: Deployment Interface (015)

This contract adds to `specs/014-jenkins-preview-deployment/contracts/pipeline-interface.md`. The service's HTTP API doesn't change.

## C-1 How a deployed copy finds its bearer tokens

The service resolves `jo.security.bearer-tokens` from `${JO_SECURITY_BEARER_TOKENS:local-dev-token}`. It uses the first of these that applies:

1. an environment variable `JO_SECURITY_BEARER_TOKENS` (preview only);
2. a property `JO_SECURITY_BEARER_TOKENS` imported from a config tree (`SPRING_CONFIG_IMPORT`), meaning the mounted file `/mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS` (AAT, and production later);
3. the default `local-dev-token`, used only by local runs, which set neither.

| Environment | Variable | Import | Mount | Effective source |
|---|---|---|---|---|
| Local (`./start.sh`, tests) | unset (tests use profile `test`) | none | none | `local-dev-token` / `test-token` |
| Preview (`PR-*`) | `"${TEST_BEARER_TOKEN}"` | `optional:configtree:/mnt/secrets/ctam/` | off (`disableKeyVaults`) | The variable |
| AAT, pipeline copy (`master`) | unset | `configtree:/mnt/secrets/ctam/` (mandatory) | `ctam-aat` | The file |
| AAT, Flux copy | unset | mandatory | `ctam-aat` | The file |
| Production (DF-13) | unset | mandatory | `ctam-prod` | The file |

**Guarantee**: in every row where the vault is mounted, case 3 can't happen. A missing directory, a missing secret or a blank value each stop start-up (research R-2).

## C-2 Pipeline → tests

| Variable | Preview | AAT (`master`) |
|---|---|---|
| `TEST_URL` | `https://ctam-jomockapi-pr-<N>.preview.platform.hmcts.net` (set by the library) | `https://ctam-jomockapi-staging.aat.platform.hmcts.net` (set by the library) |
| `TEST_BEARER_TOKEN` | `ctam-preview-token` (Jenkinsfile) | `ctam-aat` secret `jomockapi-bearer-tokens` (`loadVaultSecrets`, `master` only) |

The tests take the first comma-separated token (014 `TestTarget`). The smoke test also checks that `local-dev-token` is refused.

## C-3 Addresses

| Copy | Address |
|---|---|
| Pipeline's temporary AAT copy | `https://ctam-jomockapi-staging.aat.platform.hmcts.net` (removed after its tests) |
| Long-lived AAT copy (Flux) | `http://ctam-jomockapi-aat.service.core-compute-aat.internal` (the chart's default `ingressHost`) |
