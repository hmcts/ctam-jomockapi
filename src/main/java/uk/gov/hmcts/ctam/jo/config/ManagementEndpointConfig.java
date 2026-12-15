package uk.gov.hmcts.ctam.jo.config;

import org.springframework.boot.actuate.endpoint.ApiVersion;
import org.springframework.boot.actuate.endpoint.web.EndpointMediaTypes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

import java.util.List;

/**
 * Content types for the management endpoints ({@code /health}, {@code /health/liveness}, {@code /health/readiness}
 * and {@code /info}). Plain JSON comes first, so a caller that sends no {@code Accept} header, {@code *}{@code /*} or
 * {@code application/json} gets {@code application/json}, as {@code /health} always answered before 016. The
 * framework's vendor types are still served to a caller that asks for one (016 FR-027, research R-6). The
 * Prometheus endpoint negotiates its own text formats and isn't affected.
 */
@Configuration
public class ManagementEndpointConfig {

    @Bean
    public EndpointMediaTypes endpointMediaTypes() {
        List<String> jsonFirst = List.of(
                MediaType.APPLICATION_JSON_VALUE,
                ApiVersion.V3.getProducedMimeType().toString(),
                ApiVersion.V2.getProducedMimeType().toString());
        return new EndpointMediaTypes(jsonFirst, jsonFirst);
    }
}
