package uk.gov.hmcts.ctam.jo.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The deleted-records dataset ({@code jo.deleted}, 018 research R4). Deleted records name no reference data and the
 * route never compares dates with a reference date, so the fixture is the only setting.
 *
 * @param fixture the deleted-records fixture, as a Spring resource string such as {@code classpath:people/deleted.json}
 */
@Validated
@ConfigurationProperties("jo.deleted")
public record DeletedProperties(@NotBlank String fixture) {
}
