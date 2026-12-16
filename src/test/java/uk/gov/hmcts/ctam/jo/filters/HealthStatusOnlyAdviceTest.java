package uk.gov.hmcts.ctam.jo.filters;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.IndicatedHealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.SystemHealthDescriptor;
import org.springframework.boot.health.contributor.Status;
import uk.gov.hmcts.ctam.jo.domain.HealthResponse;
import uk.gov.hmcts.ctam.jo.exceptions.ErrorResponse;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HealthStatusOnlyAdviceTest {

    private final HealthStatusOnlyAdvice advice = new HealthStatusOnlyAdvice();

    @Test
    void appliesToEveryResponseBody() {
        assertThat(advice.supports(null, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"UP", "DOWN", "OUT_OF_SERVICE", "UNKNOWN"})
    void reducesAHealthReportToItsStatus(String code) {
        Object written = advice.beforeBodyWrite(health(IndicatedHealthDescriptor.class, new Status(code)),
                                                null, null, null, null, null);

        assertThat(written).isEqualTo(new HealthResponse(code));
    }

    @Test
    void dropsGroupsComponentsAndDetails() {
        // What the framework writes on /health: groups listed even with details and components hidden (R-4).
        SystemHealthDescriptor health = health(SystemHealthDescriptor.class, Status.UP);
        when(health.getGroups()).thenReturn(Set.of("liveness", "readiness"));

        Object written = advice.beforeBodyWrite(health, null, null, null, null, null);

        assertThat(written).isInstanceOf(HealthResponse.class).isEqualTo(new HealthResponse("UP"));
    }

    @Test
    void leavesEveryOtherBodyAsItIs() {
        HealthResponse alreadyReduced = new HealthResponse("UP");
        ErrorResponse error = new ErrorResponse("Resource not found.", Instant.EPOCH, "trace-1");
        String text = "# HELP x";

        assertThat(advice.beforeBodyWrite(alreadyReduced, null, null, null, null, null)).isSameAs(alreadyReduced);
        assertThat(advice.beforeBodyWrite(error, null, null, null, null, null)).isSameAs(error);
        assertThat(advice.beforeBodyWrite(text, null, null, null, null, null)).isSameAs(text);
        assertThat(advice.beforeBodyWrite(null, null, null, null, null, null)).isNull();
    }

    /**
     * A framework health report. Its classes are sealed or final with no public constructors, so it is mocked.
     */
    private static <T extends HealthDescriptor> T health(Class<T> type, Status status) {
        T health = mock(type);
        when(health.getStatus()).thenReturn(status);
        return health;
    }
}
