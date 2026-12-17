package uk.gov.hmcts.ctam.jo.config;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the deployment chart's bearer-token wiring (015 FR-001 to FR-006, research R-1 to R-5): the vault
 * declaration and the mandatory secrets import in {@code values.yaml}, preview's opt-out and unchanged token, and the
 * AAT template that carries no token. A deployed copy must never fall back to {@code local-dev-token} (FR-003). It
 * also checks that the probes use the chart's default health paths (016 D-9).
 */
class DeploymentValuesTest {

    private static final Path CHART = Path.of("charts/ctam-jomockapi");
    private static final String VAULT = "ctam";
    private static final String MOUNT = "/mnt/secrets/" + VAULT + "/";
    private static final String TOKEN_VARIABLE = "JO_SECURITY_BEARER_TOKENS";
    private static final String IMPORT_VARIABLE = "SPRING_CONFIG_IMPORT";

    @Test
    void defaultValuesDeclareTheBearerTokenSecretInTheCtamVault() throws IOException {
        Map<String, Object> keyVaults = map(java("values.yaml"), "keyVaults");

        assertThat(keyVaults).as("exactly one vault, ctam, resolving to ctam-<environment> (FR-001, R-1)")
                .containsOnlyKeys(VAULT);
        Map<String, Object> vault = map(keyVaults, VAULT);
        assertThat(vault).as("no suffix, mount-path or disabled overrides (R-1)").containsOnlyKeys("secrets");
        assertThat(vault.get("secrets")).as("the secret and the alias the placeholder reads (FR-001)")
                .isEqualTo(List.of(Map.of("name", "jomockapi-bearer-tokens", "alias", TOKEN_VARIABLE)));
    }

    @Test
    void defaultValuesImportTheMountedSecretsMandatorily() throws IOException {
        Map<String, Object> environment = map(java("values.yaml"), "environment");

        assertThat(environment.get(IMPORT_VARIABLE))
                .as("mandatory (no optional:) import of the declared vault's mount, so a missing mount stops "
                    + "start-up (FR-002, FR-003, R-2)")
                .isEqualTo("configtree:" + MOUNT);
        assertThat(environment).as("an environment variable would outrank the mounted file (R-2)")
                .doesNotContainKey(TOKEN_VARIABLE);
    }

    @Test
    void defaultValuesUseTheChartsWorkloadIdentityAndKeepTheVaultOn() throws IOException {
        assertThat(java("values.yaml"))
                .as("identity comes from the chart's defaults, not the deprecated aadIdentityName (FR-004, R-3)")
                .doesNotContainKey("aadIdentityName")
                .as("the vault is switched off only by preview (FR-006)")
                .doesNotContainKey("disableKeyVaults");
    }

    @Test
    void probesUseTheChartsDefaultActuatorPaths() throws IOException {
        // The java chart probes /health/readiness and /health/liveness by default, which Actuator serves (016).
        // /api/v1/healthcheck, which the probes used before, was removed (016 D-9).
        for (String file : List.of("values.yaml", "values.preview.template.yaml", "values.aat.template.yaml")) {
            assertThat(java(file)).as("%s leaves the probe paths at the chart's defaults", file)
                    .doesNotContainKeys("readinessPath", "livenessPath", "startupPath");
        }
    }

    @Test
    void previewKeepsItsPipelineTokenAndMountsNoVault() throws IOException {
        Map<String, Object> java = java("values.preview.template.yaml");
        Map<String, Object> environment = map(java, "environment");

        assertThat(java.get("disableKeyVaults")).as("preview mounts no vault (FR-006, EC-009, R-4)").isEqualTo(true);
        assertThat(environment.get(TOKEN_VARIABLE)).as("014's pipeline token, unchanged (FR-006)")
                .isEqualTo("${TEST_BEARER_TOKEN}");
        assertThat((String) environment.get(IMPORT_VARIABLE))
                .as("preview overrides the mandatory import, because it mounts nothing (FR-006, R-4)")
                .isEqualTo("optional:configtree:" + MOUNT);
        assertThat(Files.readString(CHART.resolve("values.preview.template.yaml")))
                .as("quoted, so a missing token renders \"\" and start-up fails (014 EC-003)")
                .contains(TOKEN_VARIABLE + ": \"${TEST_BEARER_TOKEN}\"");
    }

    @Test
    void aatTemplateSetsOnlyTheImageAndAddress() throws IOException {
        assertThat(java("values.aat.template.yaml"))
                .as("the pipeline's AAT copy gets its image and address, and its token only from the vault (FR-005)")
                .isEqualTo(Map.of("image", "${IMAGE_NAME}", "ingressHost", "${SERVICE_FQDN}"));
    }

    private static Map<String, Object> java(String file) throws IOException {
        Map<String, Object> values = new Yaml().load(Files.readString(CHART.resolve(file)));
        return map(values, "java");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> parent, String key) {
        assertThat(parent).as("has %s", key).containsKey(key);
        return (Map<String, Object>) parent.get(key);
    }
}
