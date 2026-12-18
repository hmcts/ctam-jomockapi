package uk.gov.hmcts.ctam.jo.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.ctam.jo.config.SecurityProperties;
import uk.gov.hmcts.ctam.jo.config.WebConfig;
import uk.gov.hmcts.ctam.jo.domain.LeaverApiResponse;
import uk.gov.hmcts.ctam.jo.domain.LeaverResponse;
import uk.gov.hmcts.ctam.jo.domain.PaginationResponse;
import uk.gov.hmcts.ctam.jo.entity.LeaverRecord;
import uk.gov.hmcts.ctam.jo.exceptions.ErrorResponseFactory;
import uk.gov.hmcts.ctam.jo.filters.BearerTokenAuthenticationFilter;
import uk.gov.hmcts.ctam.jo.filters.CorrelationIdFilter;
import uk.gov.hmcts.ctam.jo.mappers.LeaversMapperImpl;
import uk.gov.hmcts.ctam.jo.repository.LeaversRepository;
import uk.gov.hmcts.ctam.jo.services.LeaversService;
import uk.gov.hmcts.ctam.jo.services.Paginator;
import uk.gov.hmcts.ctam.jo.services.QueryParameterParser;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.LEFT_SINCE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.LEFT_SINCE_REQUIRED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.METHOD_NOT_ALLOWED;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.NOT_ACCEPTABLE;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.PAGE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.PER_PAGE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.REPEATED_QUERY_PARAMETER;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.RESOURCE_NOT_FOUND;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.UNSUPPORTED_QUERY_PARAMETER;
import static uk.gov.hmcts.ctam.jo.testsupport.TestTokens.BEARER_TOKEN;
import static uk.gov.hmcts.ctam.jo.testsupport.TestTokens.TOKEN;

/**
 * The leavers route's binding, routing and HTTP errors (017 FR-001 to FR-005, FR-010, FR-013, FR-015, FR-016). The
 * service is a spy over the real one, with real parsing, paging and mapping over a stubbed repository, so the
 * parameter checks the service owns are tested here too.
 */
@WebMvcTest(LeaversController.class)
@Import({WebConfig.class, ErrorResponseFactory.class, CorrelationIdFilter.class, BearerTokenAuthenticationFilter.class,
    LeaversService.class, QueryParameterParser.class, Paginator.class, LeaversMapperImpl.class})
@EnableConfigurationProperties(SecurityProperties.class)
@TestPropertySource(properties = "jo.security.bearer-tokens=" + TOKEN)
class LeaversControllerTest {

    static final String LEAVERS = "/api/v1/leavers";

    private static final LeaverResponse LEAVER = new LeaverResponse("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", 800001L,
            "8100001", true, LocalDate.parse("2019-02-11"), LocalDate.parse("2019-03-01"));

    private static final LeaverRecord STORED = LeaverRecord.builder().id(LEAVER.id()).perId(LEAVER.perId())
            .personalCode(LEAVER.personalCode()).leaver(true).leftOn(LEAVER.leftOn())
            .lastUpdated(LEAVER.lastUpdated()).build();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LeaversRepository repository;

    @MockitoSpyBean
    private LeaversService service;

    @BeforeEach
    void stubTheRepository() {
        given(repository.findAll()).willReturn(List.of(STORED));
    }

    private ResultActions perform(String uri) throws Exception {
        return mockMvc.perform(get(uri).header("Authorization", BEARER_TOKEN));
    }

    @Test
    void searchReturnsTheResultsAndPagination() throws Exception {
        perform(LEAVERS + "?left_since=2000-01-01")
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/json"))
                .andExpect(jsonPath("$.*", hasSize(2)))
                .andExpect(jsonPath("$.results[0].id").value(LEAVER.id()))
                .andExpect(jsonPath("$.results[0].leaver").value(true))
                .andExpect(jsonPath("$.results[0].left_on").value("2019-02-11"))
                .andExpect(jsonPath("$.pagination.results").value(1))
                .andExpect(jsonPath("$.pagination.results_per_page").value(50))
                .andExpect(jsonPath("$.pagination.more_pages").value(false));
    }

    @Test
    void theServiceReceivesTheRawStrings() throws Exception {
        doReturn(new LeaverApiResponse(List.of(), new PaginationResponse(0, 0, 7, 9, false)))
                .when(service).search(any(), any(), any());

        perform(LEAVERS + "?left_since=x&page=007&per_page=9").andExpect(status().isOk());

        verify(service).search("x", "007", "9");
    }

    // US4: invalid requests (Error Scenario Summary).

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        '' | left_since is required.
        ?page=1 | left_since is required.
        ?left_since= | left_since is required.
        ?left_since=yesterday | left_since must be a valid date.
        ?left_since=2025-06-01T00:00:00Z | left_since must be a valid date.
        ?left_since=2025-02-30 | left_since must be a valid date.
        ?left_since=2025-6-1 | left_since must be a valid date.
        """)
    void leftSinceMustBeAPresentRealDate(String query, String message) throws Exception {
        perform(LEAVERS + query).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(message));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "abc", "", "+1", " 1", "9223372036854775808"})
    void pageAndPerPageMustBePositiveWholeNumbers(String value) throws Exception {
        perform(LEAVERS + "?left_since=2000-01-01&page=" + value.replace(" ", "%20"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(PAGE_INVALID));
        perform(LEAVERS + "?left_since=2000-01-01&per_page=" + value.replace(" ", "%20"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(PER_PAGE_INVALID));
    }

    @Test
    void parametersAreCheckedLeftSinceThenPageThenPerPage() throws Exception {
        perform(LEAVERS + "?left_since=x&page=0&per_page=0").andExpect(jsonPath("$.error").value(LEFT_SINCE_INVALID));
        perform(LEAVERS + "?page=0").andExpect(jsonPath("$.error").value(LEFT_SINCE_REQUIRED));
        perform(LEAVERS + "?left_since=2000-01-01&per_page=0&page=0")
                .andExpect(jsonPath("$.error").value(PAGE_INVALID));
    }

    @ParameterizedTest
    @ValueSource(strings = {"foo=1", "updated_since=2000-01-01", "include_previous_appointments=true", "LEFT_SINCE=x"})
    void parametersTheRouteDoesNotDefineAre400(String query) throws Exception {
        perform(LEAVERS + "?left_since=2000-01-01&" + query).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(UNSUPPORTED_QUERY_PARAMETER));
        verify(service, never()).search(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"left_since=2000-01-01&left_since=2000-01-01", "left_since=2000-01-01&page=1&page=2",
        "left_since=2000-01-01&per_page=1&per_page=1"})
    void repeatedParametersAre400(String query) throws Exception {
        perform(LEAVERS + "?" + query).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(REPEATED_QUERY_PARAMETER));
        verify(service, never()).search(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {LEAVERS + "/", LEAVERS + "/x"})
    void trailingSlashesAndExtraSegmentsAre404(String uri) throws Exception {
        perform(uri).andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value(RESOURCE_NOT_FOUND));
        verify(service, never()).search(any(), any(), any());
    }

    @Test
    void otherMethodsAre405WithAllowGet() throws Exception {
        mockMvc.perform(post(LEAVERS + "?left_since=2000-01-01").header("Authorization", BEARER_TOKEN))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET"))
                .andExpect(jsonPath("$.error").value(METHOD_NOT_ALLOWED));
    }

    @ParameterizedTest
    @ValueSource(strings = {"?left_since=2000-01-01", "", "?left_since=2000-01-01&foo=1"})
    void anAcceptHeaderExcludingJsonIs406BeforeAnyParameterIsChecked(String query) throws Exception {
        mockMvc.perform(get(LEAVERS + query).header("Authorization", BEARER_TOKEN).header("Accept", "text/plain"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.error").value(NOT_ACCEPTABLE));
        verify(service, never()).search(any(), any(), any());
    }
}
