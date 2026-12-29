package uk.gov.hmcts.ctam.jo.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.ctam.jo.testsupport.PeopleFixtures.shipped;

/**
 * {@code jo.deleted} binds the shipped default and requires the fixture (018 research R4, data-model.md § 6).
 */
class DeletedPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(DeletedProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void theShippedDefaultIsTheClasspathFixture() {
        assertThat(shipped("jo.deleted", DeletedProperties.class).fixture())
                .isEqualTo("classpath:people/deleted.json");
    }

    @Test
    void configuredFixtureBinds() {
        runner.withPropertyValues("jo.deleted.fixture=file:/tmp/deleted.json").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(DeletedProperties.class).fixture()).isEqualTo("file:/tmp/deleted.json");
        });
    }

    @Test
    void missingFixtureFailsValidation() {
        runner.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void blankFixtureFailsValidation() {
        runner.withPropertyValues("jo.deleted.fixture= ").run(context -> assertThat(context).hasFailed());
    }
}
