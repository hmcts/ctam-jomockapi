package uk.gov.hmcts.ctam.jo.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.endpoint.web.EndpointMediaTypes;

import static org.assertj.core.api.Assertions.assertThat;

class ManagementEndpointConfigTest {

    private static final String[] JSON_FIRST = {
        "application/json",
        "application/vnd.spring-boot.actuator.v3+json",
        "application/vnd.spring-boot.actuator.v2+json"
    };

    private final EndpointMediaTypes mediaTypes = new ManagementEndpointConfig().endpointMediaTypes();

    @Test
    void producesPlainJsonFirstSoCallersWithoutAPreferenceGetIt() {
        // 016 FR-027: no Accept header, */* or application/json gives application/json, not the vendor type.
        assertThat(mediaTypes.getProduced()).containsExactly(JSON_FIRST);
    }

    @Test
    void consumesTheSameTypes() {
        assertThat(mediaTypes.getConsumed()).containsExactly(JSON_FIRST);
    }
}
