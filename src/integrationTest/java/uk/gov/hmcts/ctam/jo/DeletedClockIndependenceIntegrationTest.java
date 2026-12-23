package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.ctam.jo.services.DeletedService;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deleted-records responses never depend on the clock (018 FR-014, AC-004, SC-003): the same searches give
 * byte-for-byte the same responses with the clock years apart, including a search whose date is after the earlier
 * clock.
 */
class DeletedClockIndependenceIntegrationTest {

    @Configuration
    static class EarlyClock {
        @Bean
        @Primary
        Clock earlyClock() {
            return Clock.fixed(Instant.parse("2020-01-02T09:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Configuration
    static class LateClock {
        @Bean
        @Primary
        Clock lateClock() {
            return Clock.fixed(Instant.parse("2031-07-01T09:00:00Z"), ZoneOffset.UTC);
        }
    }

    private static List<String> bodies(Class<?> clock, Instant expected) {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(Application.class, clock)
                .web(WebApplicationType.NONE).profiles("test").run()) {
            assertThat(context.getBean(Clock.class).instant()).isEqualTo(expected);
            DeletedService service = context.getBean(DeletedService.class);
            JsonMapper mapper = context.getBean(JsonMapper.class);
            return List.of(mapper.writeValueAsString(service.search("2000-01-01", null, null)),
                           mapper.writeValueAsString(service.search("2022-08-17", "2", "7")),
                           mapper.writeValueAsString(service.search("2999-01-01", null, null)));
        }
    }

    @Test
    void responsesAreTheSameWithTheClockYearsApart() {
        List<String> early = bodies(EarlyClock.class, Instant.parse("2020-01-02T09:00:00Z"));
        List<String> late = bodies(LateClock.class, Instant.parse("2031-07-01T09:00:00Z"));

        assertThat(late).isEqualTo(early);
        assertThat(early.get(0)).contains("\"results\":40");
    }
}
