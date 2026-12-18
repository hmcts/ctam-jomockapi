package uk.gov.hmcts.ctam.jo.testsupport;

import org.springframework.core.io.DefaultResourceLoader;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.ctam.jo.config.LeaversProperties;
import uk.gov.hmcts.ctam.jo.repository.FixtureLeaversRepository;

/**
 * Leavers test objects for the unit suite (017 tasks T013). A leavers fixture is loaded against a People dataset,
 * since start-up checks that no leaver shares an identifier with an office holder (L-8).
 */
public final class LeaversFixtures {

    public static final String MINIMAL = "classpath:leavers/minimal.json";

    public static final String EMPTY = "classpath:leavers/empty.json";

    public static final String DEFAULT = "classpath:people/leavers.json";

    /**
     * The People fixture with no office holders, so nothing can clash.
     */
    public static final String NO_OFFICE_HOLDERS = "classpath:people/empty.json";

    /**
     * minimal.json's leavers in their held order: by left_on, then id. The first left on 2020-05-10; the other two
     * share 2021-03-01.
     */
    public static final String FIRST_ID = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";

    public static final String SECOND_ID = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";

    public static final String THIRD_ID = "cccccccc-cccc-4ccc-8ccc-cccccccccccc";

    private LeaversFixtures() {
    }

    public static LeaversProperties properties(String fixture) {
        return new LeaversProperties(fixture);
    }

    /**
     * Loads a leavers fixture against a People dataset with no office holders.
     */
    public static FixtureLeaversRepository repository(String leaversFixture) {
        return repository(leaversFixture, NO_OFFICE_HOLDERS);
    }

    /**
     * Loads a leavers fixture against a People fixture, itself loaded against the shipped reference data.
     */
    public static FixtureLeaversRepository repository(String leaversFixture, String peopleFixture) {
        return new FixtureLeaversRepository(properties(leaversFixture), PeopleFixtures.repository(peopleFixture),
                                            new DefaultResourceLoader(), JsonMapper.builder().build());
    }
}
