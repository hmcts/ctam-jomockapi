package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import uk.gov.hmcts.ctam.jo.testsupport.OperationalPaths;
import uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp;

import java.util.List;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.RESOURCE_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ReferenceDataHttp.assertError;

/**
 * Over real HTTP, in-process or against a deployed copy: every other management path gives the ordinary
 * {@code 404} (016 US3, AC-010, SC-005).
 */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
class ManagementExposureFunctionalTest {

    static final List<String> BLOCKED = OperationalPaths.BLOCKED;

    @LocalServerPort
    private int port;

    private final ReferenceDataHttp http = new ReferenceDataHttp(() -> port);

    @ParameterizedTest
    @FieldSource("BLOCKED")
    void ac010OtherManagementPathsGiveTheOrdinary404(String path) {
        assertError(http.send(HttpMethod.GET, path, null), 404, RESOURCE_NOT_FOUND);
    }
}
