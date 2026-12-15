package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Polling the operational endpoints writes no log line, as polling the healthcheck never has (016 FR-015, EC-006,
 * EC-009).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class OperationalLoggingIntegrationTest {

    /**
     * Every operational endpoint.
     */
    private static final String[] POLLED = {"/api/v1/healthcheck", "/health", "/health/liveness", "/health/readiness",
        "/info", "/prometheus"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void pollingWritesNoLogLine(CapturedOutput output) throws Exception {
        String before = output.getAll();

        for (int i = 0; i < 3; i++) {
            for (String path : POLLED) {
                assertThat(mockMvc.perform(get(path)).andReturn().getResponse().getStatus()).as(path).isEqualTo(200);
            }
        }

        assertThat(output.getAll().substring(before.length()).lines())
                .noneMatch(line -> line.contains("\"level\":\"INFO\"") || line.contains("\"level\":\"WARN\"")
                                   || line.contains("\"level\":\"ERROR\""));
    }
}
