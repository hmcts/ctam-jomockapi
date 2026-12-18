package uk.gov.hmcts.ctam.jo.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.ctam.jo.testsupport.PeopleFixtures.shipped;

/**
 * {@code jo.leavers} binds the shipped default and requires the fixture (017 research R4, data-model.md § 6).
 */
class LeaversPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(LeaversProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void theShippedDefaultIsTheClasspathFixture() {
        assertThat(shipped("jo.leavers", LeaversProperties.class).fixture())
                .isEqualTo("classpath:people/leavers.json");
    }

    @Test
    void configuredFixtureBinds() {
        runner.withPropertyValues("jo.leavers.fixture=file:/tmp/leavers.json").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(LeaversProperties.class).fixture()).isEqualTo("file:/tmp/leavers.json");
        });
    }

    @Test
    void missingFixtureFailsValidation() {
        runner.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void blankFixtureFailsValidation() {
        runner.withPropertyValues("jo.leavers.fixture= ").run(context -> assertThat(context).hasFailed());
    }
}
