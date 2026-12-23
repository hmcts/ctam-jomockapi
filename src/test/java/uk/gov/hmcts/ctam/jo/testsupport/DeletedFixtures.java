package uk.gov.hmcts.ctam.jo.testsupport;

import org.springframework.core.io.DefaultResourceLoader;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.ctam.jo.config.DeletedProperties;
import uk.gov.hmcts.ctam.jo.repository.FixtureDeletedRepository;
import uk.gov.hmcts.ctam.jo.repository.FixturePeopleRepository;

/**
 * Deleted-records test objects for the unit suite (018 tasks T010). A deleted fixture is loaded against a People and a
 * leavers dataset, since start-up checks that no deleted record shares a personal_code with either (D-7).
 */
public final class DeletedFixtures {

    public static final String MINIMAL = "classpath:deleted/minimal.json";

    public static final String EMPTY = "classpath:deleted/empty.json";

    public static final String DEFAULT = "classpath:people/deleted.json";

    /**
     * minimal.json's records in their held order: by deleted_on, then personal_code as text. "7" was deleted on
     * 2020-05-10; "10" and "9" share 2021-03-01, and "10" comes first because codes are compared as text (EC-011).
     */
    public static final String FIRST_CODE = "7";

    public static final String SECOND_CODE = "10";

    public static final String THIRD_CODE = "9";

    private DeletedFixtures() {
    }

    public static DeletedProperties properties(String fixture) {
        return new DeletedProperties(fixture);
    }

    /**
     * Loads a deleted fixture against People and leavers datasets with no records.
     */
    public static FixtureDeletedRepository repository(String deletedFixture) {
        return repository(deletedFixture, LeaversFixtures.NO_OFFICE_HOLDERS, LeaversFixtures.EMPTY);
    }

    /**
     * Loads a deleted fixture against a People fixture and a leavers fixture. The leavers are loaded against the same
     * People fixture, so the three datasets are as start-up sees them.
     */
    public static FixtureDeletedRepository repository(String deletedFixture, String peopleFixture,
                                                      String leaversFixture) {
        FixturePeopleRepository people = PeopleFixtures.repository(peopleFixture);
        return new FixtureDeletedRepository(properties(deletedFixture), people,
                                            LeaversFixtures.repository(leaversFixture, peopleFixture),
                                            new DefaultResourceLoader(), JsonMapper.builder().build());
    }
}
