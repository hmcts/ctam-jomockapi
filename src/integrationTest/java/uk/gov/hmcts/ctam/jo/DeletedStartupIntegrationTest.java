package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import uk.gov.hmcts.ctam.jo.domain.DeletedApiResponse;
import uk.gov.hmcts.ctam.jo.services.DeletedService;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The service validates the configured deleted-records fixture at start-up, against the configured office holders and
 * leavers, and refuses to start with an invalid one, naming the rule and the record (018 FR-036, AC-019); an empty
 * fixture is valid (AC-020, EC-006).
 */
class DeletedStartupIntegrationTest {

    private static ConfigurableApplicationContext start(String... properties) {
        return new SpringApplicationBuilder(Application.class)
                .web(WebApplicationType.NONE)
                .profiles("test")
                // Command-line arguments, so they override application.yml (builder properties are only defaults).
                .run(Arrays.stream(properties).map(property -> "--" + property).toArray(String[]::new));
    }

    @Test
    void duplicatedPersonalCodeStopsStartUpWithTheDocumentedMessage() {
        assertThatThrownBy(() -> start("jo.deleted.fixture=classpath:deleted/invalid-duplicate.json"))
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Invalid deleted fixture classpath:deleted/invalid-duplicate.json: duplicate personal_code "
                            + "(deleted record 7100001)");
    }

    @Test
    void emptyFixtureStartsAndEverySearchIsEmpty() {
        try (ConfigurableApplicationContext context = start("jo.deleted.fixture=classpath:deleted/empty.json")) {
            DeletedService service = context.getBean(DeletedService.class);

            for (String page : new String[] {null, "1", "2"}) {
                DeletedApiResponse response = service.search("2000-01-01", page, null);
                assertThat(response.results()).isEmpty();
                assertThat(response.pagination().results()).isZero();
                assertThat(response.pagination().pages()).isZero();
                assertThat(response.pagination().morePages()).isFalse();
            }
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        clash-office-holder.json | 9100001 | an office holder's
        clash-leaver.json | 8100001 | a leaver's
        """)
    void recordWhoseCodeIsAnOfficeHoldersOrALeaversStopsStartUp(String file, String code, String whose) {
        assertThatThrownBy(() -> start("jo.deleted.fixture=classpath:deleted/" + file))
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Invalid deleted fixture classpath:deleted/" + file + ": personal_code " + code
                            + " is also " + whose + " (deleted record " + code + ")");
    }

    @Test
    void emptyOfficeHoldersAndLeaversAcceptTheDefaultRecords() {
        try (ConfigurableApplicationContext context = start("jo.people.fixture=classpath:people/empty.json",
                                                            "jo.leavers.fixture=classpath:leavers/empty.json")) {
            assertThat(context.getBean(DeletedService.class).search("2000-01-01", null, null).pagination().results())
                    .isEqualTo(40);
        }
    }
}
