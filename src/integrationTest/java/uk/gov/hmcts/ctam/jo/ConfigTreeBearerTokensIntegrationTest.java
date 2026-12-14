package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.config.ConfigDataResourceNotFoundException;
import org.springframework.context.ConfigurableApplicationContext;
import uk.gov.hmcts.ctam.jo.config.SecurityProperties;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Deployed copies read their bearer tokens from the Key Vault secret the chart mounts as
 * {@code /mnt/secrets/ctam/JO_SECURITY_BEARER_TOKENS}, through a mandatory {@code configtree} import, and can never
 * fall back to {@code local-dev-token} (015 FR-001 to FR-003, research R-2). The application runs without the
 * {@code test} profile, so {@code application.yml}'s {@code ${JO_SECURITY_BEARER_TOKENS:local-dev-token}} is in play.
 */
class ConfigTreeBearerTokensIntegrationTest {

    private static final String SECRET_FILE = "JO_SECURITY_BEARER_TOKENS";

    @TempDir
    private Path secrets;

    @BeforeAll
    static void tokenVariableIsUnset() {
        // An environment variable outranks the mounted file (R-2), so these cases only hold where it is unset.
        assumeTrue(System.getenv(SECRET_FILE) == null, "JO_SECURITY_BEARER_TOKENS is set in this environment");
    }

    private static ConfigurableApplicationContext start(Path secretsDirectory) {
        return new SpringApplicationBuilder(Application.class)
                .web(WebApplicationType.NONE)
                .run("--spring.config.import=configtree:" + secretsDirectory + "/");
    }

    @Test
    void mountedSecretSuppliesEveryTokenAndTheTrailingNewlineIsTrimmed() throws IOException {
        Files.writeString(secrets.resolve(SECRET_FILE), "vault-a,vault-b\n");

        try (ConfigurableApplicationContext context = start(secrets)) {
            assertThat(context.getBean(SecurityProperties.class).bearerTokens())
                    .containsExactly("vault-a", "vault-b")
                    .doesNotContain("local-dev-token");
        }
    }

    @Test
    void missingMountStopsStartUpInsteadOfFallingBack() {
        assertThatThrownBy(() -> start(secrets.resolve("missing")))
                .isInstanceOf(ConfigDataResourceNotFoundException.class)
                .hasMessageContaining("cannot be found");
    }

    @Test
    void emptySecretStopsStartUp() throws IOException {
        Files.writeString(secrets.resolve(SECRET_FILE), "");

        assertThatThrownBy(() -> start(secrets))
                .rootCause()
                .hasMessage("jo.security.bearer-tokens must contain at least one non-blank token");
    }
}
