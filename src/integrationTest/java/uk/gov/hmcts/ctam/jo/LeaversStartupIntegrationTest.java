package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import uk.gov.hmcts.ctam.jo.domain.LeaverApiResponse;
import uk.gov.hmcts.ctam.jo.services.LeaversService;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The service validates the configured leavers fixture at start-up, against the configured office holders, and refuses
 * to start with an invalid one, naming the rule and the record (017 FR-036, AC-019); an empty fixture is valid
 * (AC-020, EC-006).
 */
class LeaversStartupIntegrationTest {

    private static ConfigurableApplicationContext start(String... properties) {
        return new SpringApplicationBuilder(Application.class)
                .web(WebApplicationType.NONE)
                .profiles("test")
                // Command-line arguments, so they override application.yml (builder properties are only defaults).
                .run(Arrays.stream(properties).map(property -> "--" + property).toArray(String[]::new));
    }

    @Test
    void duplicatedIdStopsStartUpWithTheDocumentedMessage() {
        assertThatThrownBy(() -> start("jo.leavers.fixture=classpath:leavers/invalid-duplicate-id.json"))
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Invalid leavers fixture classpath:leavers/invalid-duplicate-id.json: duplicate id "
                            + "(leaver aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa)");
    }

    @Test
    void emptyFixtureStartsAndEverySearchIsEmpty() {
        try (ConfigurableApplicationContext context = start("jo.leavers.fixture=classpath:leavers/empty.json")) {
            LeaversService service = context.getBean(LeaversService.class);

            for (String page : new String[] {null, "1", "2"}) {
                LeaverApiResponse response = service.search("2000-01-01", page, null);
                assertThat(response.results()).isEmpty();
                assertThat(response.pagination().results()).isZero();
                assertThat(response.pagination().pages()).isZero();
                assertThat(response.pagination().morePages()).isFalse();
            }
        }
    }

    @Test
    void emptyOfficeHoldersAcceptTheDefaultLeavers() {
        try (ConfigurableApplicationContext context = start("jo.people.fixture=classpath:people/empty.json")) {
            assertThat(context.getBean(LeaversService.class).search("2000-01-01", null, null).pagination().results())
                    .isEqualTo(60);
        }
    }

    @Test
    void anyLeaverWhoSharesAPerIdWithAnOfficeHolderStopsStartUp() {
        assertThatThrownBy(() -> start("jo.leavers.fixture=classpath:leavers/clash.json"))
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Invalid leavers fixture classpath:leavers/clash.json: per_id 900001 is also an office "
                            + "holder's (leaver aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa)");
    }
}
