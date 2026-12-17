package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.json;

/**
 * {@code GET /info} over real HTTP, in-process or against a deployed copy (016 US1).
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class InfoEndpointFunctionalTest {

    @LocalServerPort
    private int port;

    private final ReferenceDataHttp http = new ReferenceDataHttp(() -> port);

    @Test
    void ac001InfoNamesTheBuildWithoutAToken() {
        ResponseEntity<String> response = http.send(HttpMethod.GET, "/info", null);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getContentType()).hasToString("application/json");
        assertThat(response.getHeaders().containsHeader("X-Correlation-Id")).isFalse();
        JsonNode build = json(response).get("build");
        assertThat(build.get("name").asString()).isEqualTo("ctam-jomockapi");
        assertThat(build.get("version").asString()).isEqualTo("0.0.1");
    }

    @Test
    void ac002ReportsTheCommitItWasBuiltFrom() throws IOException {
        // The git details this checkout's build recorded. A deployed copy tested from the same checkout (the
        // pipeline builds and tests one commit) reports the same commit.
        Properties recorded = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/git.properties")) {
            // Only a build in a git checkout writes git.properties; a source-archive build has none (FR-003, EC-001).
            assumeTrue(in != null, "the build ran outside a git checkout, so there is no commit to compare");
            recorded.load(in);
        }

        JsonNode git = json(http.send(HttpMethod.GET, "/info", null)).get("git");

        assertThat(git.get("commit").get("id").asString()).isEqualTo(recorded.getProperty("git.commit.id.abbrev"));
    }
}
