---

description: "Task list for 015 AAT deployment with Key Vault bearer tokens"
---

# Tasks: AAT Deployment with Key Vault Bearer Tokens

**Input**: Design documents from `specs/015-aat-deployment-key-vault/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/deployment-interface.md, quickstart.md, rollout-checklist.md

**Tests**: Included. Constitution Principle XI requires automated coverage of significant behaviour, and research R-8 defines two tests.

**Organization**: Grouped by user story (spec.md). Most of the work is configuration. US4's out-of-repository steps are already written as `rollout-checklist.md`. Its in-repository tasks are the branch references and the documentation.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [X] T001 Confirm the base: branch `015-aat-deployment-key-vault` (from `014-jenkins-preview-deployment`), a clean tree apart from the untracked IDE output `bin/` (never commit it), and `./gradlew check -PskipOwasp` passing before any change, so later failures belong to this feature.

## Phase 2: Foundational

Phase 2 is empty. Nothing blocks every story: US1 owns the chart's vault, US2 the pipeline, US3 the preview values and US4 the branch references and docs.

---

## Phase 3: User Story 1: A stable AAT copy that accepts only the vault's token (P1) 🎯 MVP

**Goal**: Every copy deployed with the vault mounted reads its tokens from `/mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS` and can never fall back to `local-dev-token`.

**Independent Test**: `DeploymentValuesTest` and `ConfigTreeBearerTokensIntegrationTest` pass, and the AAT render in quickstart §3 shows the `ctam-aat` mount and the mandatory import.

### Tests for User Story 1 ⚠️

Write these first and see them fail.

- [X] T002 [P] [US1] Create `src/test/java/uk/gov/hmcts/ctam/jo/config/DeploymentValuesTest.java` (unit suite). Load YAML with `org.yaml.snakeyaml.Yaml` from `Path.of("charts/ctam-jomockapi/<file>")`, relative to the project directory, as `ReferenceDataReferencesTest` does with `Path.of("src/main/resources/...")`. Assert on `values.yaml`:
  - `java.keyVaults` has exactly one key, `ctam`;
  - its `secrets` is exactly `[{name: jomockapi-bearer-tokens, alias: JO_SECURITY_BEARER_TOKENS}]`;
  - there is no `excludeEnvironmentSuffix`, `mountPath` or `disabled`;
  - `java.environment.SPRING_CONFIG_IMPORT` equals `configtree:/mnt/secrets/ctam/`: it doesn't start with `optional:` and the path names the declared vault key;
  - `java.environment` has no `JO_SECURITY_BEARER_TOKENS`;
  - `java` has no `aadIdentityName` and no `disableKeyVaults`.

  Each assertion message cites the spec FR or research R it guards. Document the class in Javadoc as guarding 015 FR-001 to FR-006.
- [X] T003 [P] [US1] Create `src/integrationTest/java/uk/gov/hmcts/ctam/jo/ConfigTreeBearerTokensIntegrationTest.java`. Follow `PeopleStartupIntegrationTest`/`AuthenticationConfigurationIntegrationTest` for how this repository starts the application outside `@SpringBootTest`. Use a JUnit `@TempDir` and `new SpringApplicationBuilder(Application.class).run("--server.port=0", "--spring.config.import=configtree:" + dir + "/")`, without the `test` profile, so the `${JO_SECURITY_BEARER_TOKENS:local-dev-token}` placeholder is in play. Three cases:
  - (a) `ctam/JO_SECURITY_BEARER_TOKENS` holds `vault-a,vault-b\n`. The `SecurityProperties` bean's `bearerTokens()` equals `[vault-a, vault-b]` and doesn't contain `local-dev-token`. Close the context.
  - (b) The import names a missing directory. Start-up throws, and the cause chain contains `ConfigDataResourceNotFoundException`.
  - (c) The file is empty. Start-up throws, and the message chain contains `must contain at least one non-blank token`.

  If the environment running the tests sets `JO_SECURITY_BEARER_TOKENS`, (a) can't hold. Skip with `assumeTrue(System.getenv("JO_SECURITY_BEARER_TOKENS") == null)` and give the reason. Name 015 R-2 in the Javadoc.

### Implementation for User Story 1

- [X] T004 [US1] In `charts/ctam-jomockapi/values.yaml` under `java:`:
  - add `keyVaults: {ctam: {secrets: [{name: jomockapi-bearer-tokens, alias: JO_SECURITY_BEARER_TOKENS}]}}` in block style;
  - add `environment: {SPRING_CONFIG_IMPORT: "configtree:/mnt/secrets/ctam/"}`;
  - replace the "Bearer tokens are supplied per environment, never here" comment with comments explaining:
    - the vault resolves to `ctam-<global.environment>` (015 FR-001, R-1);
    - the import is deliberately not `optional:`, so a missing mount stops start-up (FR-002/FR-003, R-2);
    - `JO_SECURITY_BEARER_TOKENS` must never be set as an environment variable here or in Flux, because it would outrank the file;
    - identity comes from the chart's defaults (service account `ctam`, workload identity; R-3);
    - preview switches the mount off (FR-006).

  Keep the shipped-synthetic-data comment (014 FR-013).
- [X] T005 [US1] Raise `version` in `charts/ctam-jomockapi/Chart.yaml` from `0.0.3` to `0.0.4` (FR-007).
- [X] T006 [US1] Run T002 and T003 and see them pass: `./gradlew test --tests '*DeploymentValuesTest' integrationTest --tests '*ConfigTreeBearerTokensIntegrationTest'`. T002's preview and AAT assertions are added in T009 and T011.

**Checkpoint**: US1 complete. The chart mounts the vault and fails closed.

---

## Phase 4: User Story 2: `master` builds deploy to AAT and test with the same token (P1)

**Goal**: The pipeline's AAT copy runs the built image at the pipeline's address, and the AAT smoke and functional tests use the vault token.

**Independent Test**: `DeploymentValuesTest`'s AAT-template assertions pass. The quickstart §3 AAT render uses `${IMAGE_NAME}`/`${SERVICE_FQDN}`. `Jenkinsfile_CNP` loads the vault only on `master` (reviewed against research R-6). The Jenkins `master` build is checked in rollout step 4.

- [X] T007 [P] [US2] Create `charts/ctam-jomockapi/values.aat.template.yaml`. It contains `java.image: ${IMAGE_NAME}` and `java.ingressHost: ${SERVICE_FQDN}` with a "Don't modify below here" marker as in the preview template, plus a comment that:
  - it is applied only to the pipeline's temporary AAT copy;
  - it carries no token, because the vault supplies it (FR-005, R-5);
  - Flux's long-lived copy uses `values.yaml`'s internal host instead (FR-008).
- [X] T008 [US2] Rewrite `Jenkinsfile_CNP` per research R-6:
  - Header comment:
    - pull requests build and deploy to preview with the committed preview token, and read no vault (015 Clarifications);
    - `master` deploys a temporary copy to AAT (`ctam-jomockapi-staging`), tests it with the token from `ctam-aat`, removes it, publishes the chart and tags the image for production;
    - Flux runs the long-lived AAT copy (`cnp-flux-config`, rollout checklist);
    - the library only treats `master` as a route to live;
    - production is DF-13.
  - Keep `@Library("Infrastructure@2.13.5")`, `type`/`product`/`component`.
  - Add `def secrets = ['ctam-${env}': [secret('jomockapi-bearer-tokens', 'TEST_BEARER_TOKEN')]]`. Single quotes are required, so the library substitutes `${env}`.
  - Add the `static LinkedHashMap<String, Object> secret(String secretName, String envVar)` helper from the library README.
  - Set `env.TEST_BEARER_TOKEN = 'ctam-preview-token'` only when `env.BRANCH_NAME != 'master'`, keeping its 014 comment (never `local-dev-token`/`test-token`).
  - Inside `withPipeline(...) { if (env.BRANCH_NAME == 'master') { loadVaultSecrets(secrets) } }`, with a comment that loading on pull requests would replace preview's token (R-6, FR-010).
  - On `master` the preview token is not set, so a skipped vault load fails the tests instead of sending preview's token.
  - Remove the "AAT and beyond are deferred item DF-12" and "Preview uses no Key Vault … Shared environments will hold their tokens in Key Vault instead (DF-12)" wording (FR-011).
- [X] T009 [US2] Extend `DeploymentValuesTest` (T002): `values.aat.template.yaml` has exactly the keys `java.image` = `${IMAGE_NAME}` and `java.ingressHost` = `${SERVICE_FQDN}`, with no `environment`, `keyVaults` or `disableKeyVaults` (FR-005).

**Checkpoint**: US2's repository side is complete. Its Jenkins proof is rollout step 4.

---

## Phase 5: User Story 3: Preview is unchanged (P2)

**Goal**: Preview keeps 014's token, mounts no vault and still starts despite the mandatory import in `values.yaml`.

**Independent Test**: `DeploymentValuesTest`'s preview assertions pass. The quickstart §3 preview render has no `SecretProviderClass`, no `vault-ctam` volume, `JO_SECURITY_BEARER_TOKENS=ctam-preview-token` and an `optional:` import. A pull-request build passes as before.

- [X] T010 [US3] In `charts/ctam-jomockapi/values.preview.template.yaml` under `java:`:
  - add `disableKeyVaults: true`, with a comment: the pipeline deploys preview as environment `aat` with vaults on, so without this preview would mount `ctam-aat` through an identity preview doesn't have (015 EC-009, R-4);
  - add `SPRING_CONFIG_IMPORT: "optional:configtree:/mnt/secrets/ctam/"` under `environment`, with a comment: it overrides `values.yaml`'s mandatory import because preview mounts nothing, and its token comes from the variable;
  - keep `JO_SECURITY_BEARER_TOKENS: "${TEST_BEARER_TOKEN}"` and its comment unchanged, but reword "(014 FR-012, amended 2026-11-23)" to also cite 015 Clarifications 2026-12-04.
- [X] T011 [US3] Extend `DeploymentValuesTest`: the preview template has `java.disableKeyVaults == true`, `java.environment.JO_SECURITY_BEARER_TOKENS` equal to the literal `${TEST_BEARER_TOKEN}`, and `java.environment.SPRING_CONFIG_IMPORT` starting with `optional:configtree:/mnt/secrets/ctam/`. Also check the raw file text contains `"${TEST_BEARER_TOKEN}"` with the quotes, because quoting is what makes a missing token render `""` (014 EC-003).

**Checkpoint**: US3 complete. Preview behaves as in 014.

---

## Phase 6: User Story 4: The team can finish the rollout outside the repository (P3)

**Goal**: Every current reference says `master`, and the docs point to the rollout checklist. FR-012 to FR-016.

**Independent Test**: `git grep -n -E '\bmain\b' -- .github Jenkinsfile_CNP Jenkinsfile_nightly README.md CNP-ONBOARDING-PLAN.md CLAUDE.md`, with every hit reviewed by hand: none may name `main` as the current default branch (words such as "main-code" and "the main CI build" are fine). The README and `CNP-ONBOARDING-PLAN.md` describe AAT and link the checklist.

- [X] T012 [P] [US4] `.github/workflows/ci.yml` and `.github/workflows/codeql.yml`: change `push: branches: [main]` to `[master]`. Leave `pull_request` and the CodeQL schedule alone (R-7). *Amended after code review (2026-12-09): `[main, master]` until the rename, so pushes to `main` between merging 015 and the rename are still checked; rollout step 3.7 removes `main`.*
- [X] T013 [P] [US4] `Jenkinsfile_nightly`: header comment says it runs on `master` every weekday. Add that the CFT Jenkins nightly organisation folder discovers only `master` and `nightly-dev`, which is why the branch rename is needed (R-7). Keep the code unchanged.
- [X] T014 [US4] `CNP-ONBOARDING-PLAN.md`:
  - Design line: add `specs/015-aat-deployment-key-vault/`.
  - Status badges: "⏸ Deferred (DF-12)" becomes "🔄 DF-12 in progress (015)". Keep ⏸ for DF-13 (production).
  - Goal: add AAT from `master` with Key Vault tokens.
  - Names table:
    - default branch `master` (rename pending, rollout step 3);
    - **AAT key vault** `ctam-aat` (rg `ctam-aat`);
    - **AAT bearer-token secret** `jomockapi-bearer-tokens`;
    - **Managed identity** `ctam-aat-mi`;
    - **AAT URL (Flux)** `ctam-jomockapi-aat.service.core-compute-aat.internal`;
    - **AAT URL (pipeline test copy)** `ctam-jomockapi-staging.aat.platform.hmcts.net`;
    - **Secrets mount** `/mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS`.
  - Phases:
    - 1.6: protection is the default-branch ruleset;
    - 2.9: `values.aat.template.yaml` done, `enableAksStagingDeployment()` not needed (dead flag, R-5);
    - 3.2: done for preview, needed for AAT;
    - 4.2/4.3: AAT workload identity and HelmRelease, rollout steps 2 and 5;
    - 5.1–5.4: vault and identity exist (ctam-shared-infrastructure), the secret is rollout step 1;
    - 6.3: nightly on `master`;
    - add the AAT verification rows from rollout step 6.
  - Known gotchas: replace "`main`, not `master`" with the rename ordering (EC-007). Keep the `SPRING_CONFIG_IMPORT` gotcha, which is now true again, and add that `JO_SECURITY_BEARER_TOKENS` must never be set as an environment variable in AAT. Add that `helm template` shows `usePodIdentity` offline (R-3).
  - Link `specs/015-aat-deployment-key-vault/rollout-checklist.md`.
  - Phase 2 intro: there is no Terraform, because the vault is in ctam-shared-infrastructure.
- [X] T015 [US4] `README.md`:
  - Rewrite the Jenkins "Branches" text (around lines 360–380) for `master`: pull requests go to preview, `master` goes to AAT, nightly runs on `master`.
  - Add a "Bearer tokens by environment" subsection:
    - the table from `contracts/deployment-interface.md` C-1;
    - how to add or rotate the AAT secret (`az keyvault secret set`, restart), with no example value;
    - never set `JO_SECURITY_BEARER_TOKENS` in AAT values or Flux.
  - Add "Checking an AAT copy" (health check, `local-dev-token` refused, Postman with `--env-var baseUrl=... --env-var bearerToken=...` and the token never committed).
  - Update the "External prerequisites" list to point to the rollout checklist.
  - Remove statements that no Key Vault is used except for preview.
- [X] T016 [US4] `CLAUDE.md`:
  - Update the 014 entry's "Jenkins does nothing on `main`" and "DF-12 (open)" phrases to say AAT is handled by 015.
  - Add a `015-aat-deployment-key-vault — implemented` entry under "Current repo state" in the existing style. Cover:
    - the chart vault `ctam` (secret `jomockapi-bearer-tokens`, alias `JO_SECURITY_BEARER_TOKENS`, mandatory `SPRING_CONFIG_IMPORT`);
    - preview's `disableKeyVaults` plus `optional:` import with the unchanged token;
    - `values.aat.template.yaml`;
    - `Jenkinsfile_CNP` with the vault token on `master` only;
    - workflows on `master`;
    - `DeploymentValuesTest` and `ConfigTreeBearerTokensIntegrationTest`;
    - no main-code change;
    - rollout checklist steps outside the repo;
    - DF-12 in progress until the first AAT deployment, DF-13 production open.
  - Leave 001's "merged to `main`" (history).

**Checkpoint**: All in-repository work done. The rest is in `rollout-checklist.md`.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T017 Run `./gradlew build -PskipOwasp`, then `./gradlew check` with OWASP if an NVD key is available locally. Otherwise record that CI runs it. Every suite, Checkstyle (including the new tests) and the coverage gate must pass.
- [X] T018 Render the chart for AAT and preview per `quickstart.md` §3, in a temporary copy so `charts/ctam-jomockapi/charts/` and `Chart.lock` are not created in the repository. Check every "expect" bullet. Record the exact labels and resource names the render shows (release-name label, SecretProviderClass name, Deployment name) and correct `rollout-checklist.md` step 6 (`-l app.kubernetes.io/name=...`, `ctam-jomockapi-ctam`, `ctam-jomockapi-java`) if they differ.
- [X] T019 Secret scan:
  - `git grep -n -I -E "(ctam-aat|jomockapi-bearer-tokens).*(=|:)\s*['\"][A-Za-z0-9+/=_-]{16,}"` must find nothing;
  - `git diff 014-jenkins-preview-deployment --stat` must show no file that holds a token value;
  - the only committed token is still `ctam-preview-token` (FR-017).
- [X] T020 Run the `main` reference check from US4's Independent Test and the quickstart §2 jar check, then mark the spec's checklist and this file's tasks done.
- [X] T021 Commit in logical steps: chart and tests; Jenkinsfiles; workflows; docs. End each message with the attribution trailer.

---

## Dependencies & Execution Order

- T001 comes first.
- US1 (T002–T006) is the MVP.
- US2 (T007–T009) and US3 (T010–T011) touch different chart files and can follow US1 in either order. Their test extensions (T009, T011) edit `DeploymentValuesTest`, so run them one after the other.
- US4 (T012–T016) is independent of US1–US3, apart from the docs describing them, so write the docs last.
- The Polish tasks (T017–T021) come after everything else.

### Parallel Opportunities

- T002 ∥ T003 (different suites).
- T007 ∥ T012 ∥ T013 (different files).
- T014 ∥ T015 are possible but share wording. Writing them one after the other keeps them consistent.

## Implementation Strategy

1. **MVP**: US1. Deployed copies can read the vault and fail closed.
2. US2 and US3, so the pipeline can deploy to AAT without changing preview.
3. US4: the branch references and docs, then Polish.
4. Merge, then follow `rollout-checklist.md`. The rollout itself is outside this repository.

## Implementation notes (2026-12-04)

- **T002/T009/T011**: `DeploymentValuesTest` was written in full at the start (5 tests) and failed 4 of 5 before the chart changed.
- **T003**: Spring throws `ConfigDataResourceNotFoundException` directly ("… cannot be found"), not as a cause, so the assertion matches the thrown exception itself. Two of the three cases passed before any change, because they describe Spring's behaviour, not new code.
- **T008**: The Jenkinsfiles were syntax-checked with Gradle's bundled Groovy 4.0.33 parser (conversion phase). The library behaviour itself can only be checked on Jenkins (rollout step 4).
- **T017**: `./gradlew build -PskipOwasp` passed: unit 850, integration 51, functional 719, smoke 22; 0 failed, 0 skipped. The OWASP scan was not run locally (no NVD key); GitHub Actions and the Jenkins Security stage run it.
- **T018**: Rendered with `java` 6.1.1 for AAT (`ctam-jomockapi-staging`), Flux (`ctam-jomockapi`) and preview (`ctam-jomockapi-pr-1`); `helm lint` passed.
  - AAT and Flux: `keyvaultName: "ctam-aat"`, `objectName: jomockapi-bearer-tokens`, `objectAlias: JO_SECURITY_BEARER_TOKENS`, volume `vault-ctam` at `/mnt/secrets/ctam`, `serviceAccountName: ctam`, `azure.workload.identity/use: "true"`, `SPRING_CONFIG_IMPORT=configtree:/mnt/secrets/ctam/`, no `JO_SECURITY_BEARER_TOKENS`.
  - Hosts: AAT `ctam-jomockapi-staging.aat.platform.hmcts.net`; Flux `ctam-jomockapi-aat.service.core-compute-aat.internal`.
  - Preview: no SecretProviderClass and no vault volume; `JO_SECURITY_BEARER_TOKENS=ctam-preview-token` and an `optional:` import.
  - Names: Deployment `<release>-java`, SecretProviderClass `<release>-java-ctam`. The checklist was corrected from `ctam-jomockapi-ctam` to `ctam-jomockapi-java-ctam`.
- **T020**: The quickstart §2 jar check is the research R-2 spike, now automated by `ConfigTreeBearerTokensIntegrationTest`.
