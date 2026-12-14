# Quickstart: Validate 015 (AAT Deployment with Key Vault Bearer Tokens)

## 1. Repository checks (no Azure access needed)

```bash
./gradlew build                 # compile, Checkstyle, all four suites, coverage, OWASP (add -PskipOwasp locally)
```

Expect `DeploymentValuesTest` (unit) and `ConfigTreeBearerTokensIntegrationTest` (integration) to pass, along with every existing test.

## 2. Reproduce the token mount by hand (Java 25)

This reproduces research R-2 against the built jar.

```bash
./gradlew assemble
D=$(mktemp -d); mkdir "$D/ctam"; printf 'vault-a,vault-b\n' > "$D/ctam/JO_SECURITY_BEARER_TOKENS"
SPRING_CONFIG_IMPORT="configtree:$D/ctam/" java -jar build/libs/ctam-jomockapi.jar --server.port=18089 &
curl -s -o /dev/null -w '%{http_code}\n' -H 'Authorization: Bearer vault-b' localhost:18089/api/v1/reference_data/genders          # 200
curl -s -o /dev/null -w '%{http_code}\n' -H 'Authorization: Bearer local-dev-token' localhost:18089/api/v1/reference_data/genders  # 401
kill %1
SPRING_CONFIG_IMPORT="configtree:$D/missing/" java -jar build/libs/ctam-jomockapi.jar --server.port=18089   # APPLICATION FAILED TO START
```

## 3. Render the chart for preview and AAT

This needs `helm` and a login to `hmctsprod.azurecr.io`. Render from a copy, so the downloaded dependencies stay out of the repository.

```bash
az acr login --name hmctsprod --expose-token --query accessToken -o tsv \
  | helm registry login hmctsprod.azurecr.io --username 00000000-0000-0000-0000-000000000000 --password-stdin
W=$(mktemp -d); cp -R charts/ctam-jomockapi "$W/"
helm dependency update "$W/ctam-jomockapi"

# AAT (what the pipeline does on master, with example substitutions)
IMAGE_NAME=hmctsprod.azurecr.io/ctam/jomockapi:staging-abc SERVICE_FQDN=ctam-jomockapi-staging.aat.platform.hmcts.net \
  envsubst < "$W/ctam-jomockapi/values.aat.template.yaml" > "$W/aat.yaml"
helm template ctam-jomockapi-staging "$W/ctam-jomockapi" -n ctam -f "$W/aat.yaml" \
  --set global.environment=aat --set global.enableKeyVaults=true --set global.tenantId=example-tenant

# Preview
TEST_BEARER_TOKEN=ctam-preview-token IMAGE_NAME=example SERVICE_FQDN=ctam-jomockapi-pr-1.preview.platform.hmcts.net \
  envsubst < "$W/ctam-jomockapi/values.preview.template.yaml" > "$W/preview.yaml"
helm template ctam-jomockapi-pr-1 "$W/ctam-jomockapi" -n ctam -f "$W/preview.yaml" \
  --set global.environment=aat --set global.enableKeyVaults=true --set global.tenantId=example-tenant
```

**AAT render, expect**:

- a `SecretProviderClass` with `keyvaultName: "ctam-aat"` and `objectName: jomockapi-bearer-tokens` / `objectAlias: JO_SECURITY_BEARER_TOKENS`;
- in the Deployment, volume `vault-ctam` (CSI) mounted at `/mnt/secrets/ctam`, `serviceAccountName: ctam`, label `azure.workload.identity/use: "true"` and env `SPRING_CONFIG_IMPORT=configtree:/mnt/secrets/ctam/`;
- no `JO_SECURITY_BEARER_TOKENS` env.

Offline, the `SecretProviderClass` shows `usePodIdentity: "true"`. That's because `helm template` can't look up the service account's client id. On a cluster it is `clientID: <ctam-aat-mi>` (research R-3).

**Preview render, expect**:

- no `SecretProviderClass` and no `vault-ctam` volume;
- env `JO_SECURITY_BEARER_TOKENS=ctam-preview-token` and `SPRING_CONFIG_IMPORT=optional:configtree:/mnt/secrets/ctam/`.

## 4. In Jenkins and AAT

Follow `rollout-checklist.md`, steps 4 and 6.
