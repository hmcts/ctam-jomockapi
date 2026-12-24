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
import uk.gov.hmcts.ctam.jo.domain.DeletedApiResponse;
import uk.gov.hmcts.ctam.jo.domain.PaginationResponse;
import uk.gov.hmcts.ctam.jo.entity.DeletedRecord;
import uk.gov.hmcts.ctam.jo.exceptions.ErrorResponseFactory;
import uk.gov.hmcts.ctam.jo.filters.BearerTokenAuthenticationFilter;
import uk.gov.hmcts.ctam.jo.filters.CorrelationIdFilter;
import uk.gov.hmcts.ctam.jo.mappers.DeletedMapperImpl;
import uk.gov.hmcts.ctam.jo.repository.DeletedRepository;
import uk.gov.hmcts.ctam.jo.services.DeletedService;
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
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.DELETED_SINCE_INVALID;
import static uk.gov.hmcts.ctam.jo.testsupport.ContractMessages.DELETED_SINCE_REQUIRED;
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
 * The deleted route's binding, routing and HTTP errors (018 FR-001 to FR-005, FR-010, FR-013, FR-015, FR-016). The
 * service is a spy over the real one, with real parsing, paging and mapping over a stubbed repository, so the
 * parameter checks the service owns are tested here too.
 */
@WebMvcTest(DeletedController.class)
@Import({WebConfig.class, ErrorResponseFactory.class, CorrelationIdFilter.class, BearerTokenAuthenticationFilter.class,
    DeletedService.class, QueryParameterParser.class, Paginator.class, DeletedMapperImpl.class})
@EnableConfigurationProperties(SecurityProperties.class)
@TestPropertySource(properties = "jo.security.bearer-tokens=" + TOKEN)
class DeletedControllerTest {

    static final String DELETED = "/api/v1/deleted";

    private static final DeletedRecord STORED = DeletedRecord.builder().personalCode("7100001").deleted(true)
            .deletedOn(LocalDate.parse("2019-02-11")).lastUpdated(LocalDate.parse("2019-03-01")).build();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DeletedRepository repository;

    @MockitoSpyBean
    private DeletedService service;

    @BeforeEach
    void stubTheRepository() {
        given(repository.findAll()).willReturn(List.of(STORED));
    }

    private ResultActions perform(String uri) throws Exception {
        return mockMvc.perform(get(uri).header("Authorization", BEARER_TOKEN));
    }

    @Test
    void searchReturnsTheResultsAndPagination() throws Exception {
        perform(DELETED + "?deleted_since=2000-01-01")
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/json"))
                .andExpect(jsonPath("$.*", hasSize(2)))
                .andExpect(jsonPath("$.results[0].*", hasSize(4)))
                .andExpect(jsonPath("$.results[0].personal_code").value("7100001"))
                .andExpect(jsonPath("$.results[0].deleted").value(true))
                .andExpect(jsonPath("$.results[0].deleted_on").value("2019-02-11"))
                .andExpect(jsonPath("$.results[0].last_updated").value("2019-03-01"))
                .andExpect(jsonPath("$.pagination.results").value(1))
                .andExpect(jsonPath("$.pagination.results_per_page").value(50))
                .andExpect(jsonPath("$.pagination.more_pages").value(false));
    }

    @Test
    void theServiceReceivesTheRawStrings() throws Exception {
        doReturn(new DeletedApiResponse(List.of(), new PaginationResponse(0, 0, 7, 9, false)))
                .when(service).search(any(), any(), any());

        perform(DELETED + "?deleted_since=x&page=007&per_page=9").andExpect(status().isOk());

        verify(service).search("x", "007", "9");
    }

    // US4: invalid requests (Error Scenario Summary).

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        '' | deleted_since is required.
        ?page=1 | deleted_since is required.
        ?deleted_since= | deleted_since is required.
        ?deleted_since=yesterday | deleted_since must be a valid date.
        ?deleted_since=2025-06-01T00:00:00Z | deleted_since must be a valid date.
        ?deleted_since=2025-02-30 | deleted_since must be a valid date.
        ?deleted_since=2025-6-1 | deleted_since must be a valid date.
        ?deleted_since=２０２５-01-01 | deleted_since must be a valid date.
        """)
    void deletedSinceMustBeAPresentRealDate(String query, String message) throws Exception {
        perform(DELETED + query).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(message));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "abc", "", "+1", " 1", "9223372036854775808"})
    void pageAndPerPageMustBePositiveWholeNumbers(String value) throws Exception {
        perform(DELETED + "?deleted_since=2000-01-01&page=" + value.replace(" ", "%20"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(PAGE_INVALID));
        perform(DELETED + "?deleted_since=2000-01-01&per_page=" + value.replace(" ", "%20"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(PER_PAGE_INVALID));
    }

    @Test
    void parametersAreCheckedDeletedSinceThenPageThenPerPage() throws Exception {
        perform(DELETED + "?deleted_since=x&page=0&per_page=0")
                .andExpect(jsonPath("$.error").value(DELETED_SINCE_INVALID));
        perform(DELETED + "?page=0").andExpect(jsonPath("$.error").value(DELETED_SINCE_REQUIRED));
        perform(DELETED + "?deleted_since=2000-01-01&per_page=0&page=0")
                .andExpect(jsonPath("$.error").value(PAGE_INVALID));
    }

    @ParameterizedTest
    @ValueSource(strings = {"foo=1", "updated_since=2000-01-01", "include_previous_appointments=true",
        "left_since=2000-01-01", "DELETED_SINCE=x"})
    void parametersTheRouteDoesNotDefineAre400(String query) throws Exception {
        perform(DELETED + "?deleted_since=2000-01-01&" + query).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(UNSUPPORTED_QUERY_PARAMETER));
        verify(service, never()).search(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"deleted_since=2000-01-01&deleted_since=2000-01-01",
        "deleted_since=2000-01-01&page=1&page=2", "deleted_since=2000-01-01&per_page=1&per_page=1"})
    void repeatedParametersAre400(String query) throws Exception {
        perform(DELETED + "?" + query).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(REPEATED_QUERY_PARAMETER));
        verify(service, never()).search(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {DELETED + "/", DELETED + "/x"})
    void trailingSlashesAndExtraSegmentsAre404(String uri) throws Exception {
        perform(uri).andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value(RESOURCE_NOT_FOUND));
        verify(service, never()).search(any(), any(), any());
    }

    @Test
    void otherMethodsAre405WithAllowGet() throws Exception {
        mockMvc.perform(post(DELETED + "?deleted_since=2000-01-01").header("Authorization", BEARER_TOKEN))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET"))
                .andExpect(jsonPath("$.error").value(METHOD_NOT_ALLOWED));
    }

    @ParameterizedTest
    @ValueSource(strings = {"?deleted_since=2000-01-01", "", "?deleted_since=2000-01-01&foo=1"})
    void anAcceptHeaderExcludingJsonIs406BeforeAnyParameterIsChecked(String query) throws Exception {
        mockMvc.perform(get(DELETED + query).header("Authorization", BEARER_TOKEN).header("Accept", "text/plain"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.error").value(NOT_ACCEPTABLE));
        verify(service, never()).search(any(), any(), any());
    }
}
