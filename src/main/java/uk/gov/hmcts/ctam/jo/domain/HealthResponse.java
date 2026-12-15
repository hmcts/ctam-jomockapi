package uk.gov.hmcts.ctam.jo.domain;

import io.swagger.v3.oas.annotations.media.Schema;

public record HealthResponse(
        @Schema(description = "Health indicator: always \"ok\" from the healthcheck when the application can serve "
                              + "HTTP requests; \"UP\", \"OUT_OF_SERVICE\" or \"DOWN\" from the platform health "
                              + "endpoints.",
                example = "ok")
        String status) {
}
