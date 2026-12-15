package uk.gov.hmcts.ctam.jo.filters;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.RESOURCE_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ErrorResponseAssertions.assertErrorBody;
import static uk.gov.hmcts.ctam.jo.testsupport.RequestFixtures.errorResponseFactory;
import static uk.gov.hmcts.ctam.jo.testsupport.RequestFixtures.servletRequest;

class UnknownHealthPathFilterTest {

    private final UnknownHealthPathFilter filter = new UnknownHealthPathFilter(errorResponseFactory(Instant.EPOCH));

    private final MockHttpServletResponse response = new MockHttpServletResponse();

    private final MockFilterChain chain = new MockFilterChain();

    @ParameterizedTest
    @ValueSource(strings = {"/health/diskSpace", "/health/ping", "/health/anything", "/health/liveness/x",
        "/health/readiness/x", "/health/"})
    void sendsOtherHealthPathsToTheOrdinary404(String path) throws Exception {
        filter.doFilter(servletRequest(path), response, chain);

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentType()).startsWith("application/json");
        assertErrorBody(response.getContentAsString(), RESOURCE_NOT_FOUND);
        assertThat(chain.getRequest()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/health", "/health/liveness", "/health/readiness", "/healthz", "/healthcheck",
        "/api/v1/healthcheck", "/info", "/prometheus", "/api/v1/health/x"})
    void passesEverythingElseOn(String path) throws Exception {
        filter.doFilter(servletRequest(path), response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
