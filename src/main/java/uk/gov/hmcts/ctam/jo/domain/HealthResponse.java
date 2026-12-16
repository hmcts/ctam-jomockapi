package uk.gov.hmcts.ctam.jo.domain;

import io.swagger.v3.oas.annotations.media.Schema;

public record HealthResponse(
        @Schema(description = "Health indicator: \"UP\", \"OUT_OF_SERVICE\" or \"DOWN\".",
                example = "UP")
        String status) {
}
