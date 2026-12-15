package uk.gov.hmcts.ctam.jo.filters;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import uk.gov.hmcts.ctam.jo.config.ApiPaths;
import uk.gov.hmcts.ctam.jo.exceptions.ErrorMessages;
import uk.gov.hmcts.ctam.jo.exceptions.ErrorResponseFactory;
import uk.gov.hmcts.ctam.jo.util.LogSanitiser;

import java.io.IOException;
import java.util.Set;

/**
 * Answers every path below {@code /health/} except liveness and readiness with the ordinary {@code 404} in the shared
 * error shape (016 FR-024, research R-5, Principle IX). The framework's own reply to an unknown health path is a
 * {@code 404} with an empty body. It runs after the correlation-ID and authentication filters, so these responses
 * carry a correlation ID like any other unknown path, and it logs the rejection at WARN as the exception handler does.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
public class UnknownHealthPathFilter extends OncePerRequestFilter {

    private static final String HEALTH_PREFIX = ApiPaths.PLATFORM_HEALTH + "/";

    private static final Set<String> SERVED = Set.of(ApiPaths.HEALTH_LIVENESS, ApiPaths.HEALTH_READINESS);

    private final ErrorResponseFactory errorResponseFactory;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = RequestPaths.path(request);
        return !path.startsWith(HEALTH_PREFIX) || SERVED.contains(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException {
        log.warn("Request rejected: status=404 error=\"{}\" method={} path={} detail=unknown health path",
                 ErrorMessages.RESOURCE_NOT_FOUND, LogSanitiser.sanitise(request.getMethod()),
                 LogSanitiser.sanitise(request.getRequestURI()));
        errorResponseFactory.write(request, response, HttpStatus.NOT_FOUND, ErrorMessages.RESOURCE_NOT_FOUND);
    }
}
