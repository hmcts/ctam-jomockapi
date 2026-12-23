package uk.gov.hmcts.ctam.jo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.ctam.jo.repository.DeletedRepository;
import uk.gov.hmcts.ctam.jo.repository.LeaversRepository;
import uk.gov.hmcts.ctam.jo.repository.PeopleRepository;
import uk.gov.hmcts.ctam.jo.services.ReferenceDataService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.INTERNAL_SERVER_ERROR;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.APPOINTMENT_TITLES;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.DELETED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.LEAVERS;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractPaths.PEOPLE;
import static uk.gov.hmcts.ctam.jo.testsupport.ErrorResponseAssertions.assertErrorBody;
import static uk.gov.hmcts.ctam.jo.testsupport.TestTokens.BEARER_TOKEN;

/**
 * An unexpected failure returns 500 in the shared shape and exposes no internals (spec EC-010, FR-026), and is
 * logged at ERROR with the correlation ID (Principles IX and XIV).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class InternalFailureIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReferenceDataService service;

    @MockitoBean
    private PeopleRepository peopleRepository;

    @MockitoBean
    private LeaversRepository leaversRepository;

    @MockitoBean
    private DeletedRepository deletedRepository;

    @Test
    void unexpectedExceptionReturns500WithoutInternalsAndIsLoggedAtError(CapturedOutput output) throws Exception {
        given(service.getAll(anyString())).willThrow(new IllegalStateException("boom /secret/path"));

        MockHttpServletResponse response = mockMvc.perform(get(APPOINTMENT_TITLES)
                .header("Authorization", BEARER_TOKEN)
                .header("X-Correlation-Id", "int-500")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(500);
        JsonNode body = assertErrorBody(response.getContentAsString(), INTERNAL_SERVER_ERROR);
        assertThat(body.get("traceId").asString()).isEqualTo("int-500");
        assertThat(response.getContentAsString())
                .doesNotContain("boom", "IllegalStateException", "/secret/path", "at uk.gov");

        assertThat(output.getAll().lines().filter(line -> line.contains("\"correlationId\":\"int-500\"")))
                .anySatisfy(line -> assertThat(line).contains("\"level\":\"ERROR\"", "Unhandled exception"));
    }

    // 013 EC-011: a People route fails the same way.
    @Test
    void anUnexpectedPeopleFailureReturns500WithoutInternals() throws Exception {
        given(peopleRepository.findAll()).willThrow(new IllegalStateException("boom /secret/people"));

        MockHttpServletResponse response = mockMvc.perform(get(PEOPLE + "?updated_since=2000-01-01")
                .header("Authorization", BEARER_TOKEN)
                .header("X-Correlation-Id", "int-people-500")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(500);
        JsonNode body = assertErrorBody(response.getContentAsString(), INTERNAL_SERVER_ERROR);
        assertThat(body.get("traceId").asString()).isEqualTo("int-people-500");
        assertThat(response.getContentAsString()).doesNotContain("boom", "IllegalStateException", "/secret/people");
    }

    // 017 EC-010: the leavers route fails the same way.
    @Test
    void anUnexpectedLeaversFailureReturns500WithoutInternals() throws Exception {
        given(leaversRepository.findAll()).willThrow(new IllegalStateException("boom /secret/leavers"));

        MockHttpServletResponse response = mockMvc.perform(get(LEAVERS + "?left_since=2000-01-01")
                .header("Authorization", BEARER_TOKEN)
                .header("X-Correlation-Id", "int-leavers-500")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("int-leavers-500");
        JsonNode body = assertErrorBody(response.getContentAsString(), INTERNAL_SERVER_ERROR);
        assertThat(body.get("traceId").asString()).isEqualTo("int-leavers-500");
        assertThat(response.getContentAsString())
                .doesNotContain("boom", "IllegalStateException", "/secret/leavers", "at uk.gov");
    }

    // 018 EC-010: the deleted route fails the same way.
    @Test
    void anUnexpectedDeletedFailureReturns500WithoutInternals() throws Exception {
        given(deletedRepository.findAll()).willThrow(new IllegalStateException("boom /secret/deleted"));

        MockHttpServletResponse response = mockMvc.perform(get(DELETED + "?deleted_since=2000-01-01")
                .header("Authorization", BEARER_TOKEN)
                .header("X-Correlation-Id", "int-deleted-500")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("int-deleted-500");
        JsonNode body = assertErrorBody(response.getContentAsString(), INTERNAL_SERVER_ERROR);
        assertThat(body.get("traceId").asString()).isEqualTo("int-deleted-500");
        assertThat(response.getContentAsString())
                .doesNotContain("boom", "IllegalStateException", "/secret/deleted", "at uk.gov");
    }
}
