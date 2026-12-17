package uk.gov.hmcts.ctam.jo.filters;

import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import uk.gov.hmcts.ctam.jo.domain.HealthResponse;

/**
 * Reduces every health report to its {@code status}, so {@code /health}, {@code /health/liveness} and
 * {@code /health/readiness} answer exactly {@code {"status":"UP"}} (016 FR-022, research R-4). The framework lists
 * its group names on {@code /health} even with details and components hidden, and has no setting to stop it. The
 * HTTP status ({@code 503} for {@code OUT_OF_SERVICE} and {@code DOWN}) is already set and is unaffected. Every
 * other body passes through unchanged.
 */
@ControllerAdvice
public class HealthStatusOnlyAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        return body instanceof HealthDescriptor health ? new HealthResponse(health.getStatus().getCode()) : body;
    }
}
