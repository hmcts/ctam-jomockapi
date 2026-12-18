package uk.gov.hmcts.ctam.jo.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The leavers dataset ({@code jo.leavers}, 017 research R4). Leavers name no reference data and the route never
 * compares dates with a reference date, so the fixture is the only setting.
 *
 * @param fixture the leavers fixture, as a Spring resource string such as {@code classpath:people/leavers.json}
 */
@Validated
@ConfigurationProperties("jo.leavers")
public record LeaversProperties(@NotBlank String fixture) {
}
