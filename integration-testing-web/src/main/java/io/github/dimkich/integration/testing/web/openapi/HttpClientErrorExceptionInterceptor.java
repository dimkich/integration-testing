package io.github.dimkich.integration.testing.web.openapi;

import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import lombok.RequiredArgsConstructor;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.HttpMessageConverterExtractor;
import org.springframework.web.client.RestClientResponseException;

/**
 * Converts a {@link RestClientResponseException} into a {@link ResponseEntity} for API methods
 * that return {@code ResponseEntity}.
 */
@RequiredArgsConstructor
public class HttpClientErrorExceptionInterceptor implements MethodInterceptor {
    private final HttpMessageConverterExtractor<?> extractor;

    @Nullable
    @Override
    public Object invoke(@Nonnull MethodInvocation invocation) throws Throwable {
        try {
            return invocation.proceed();
        } catch (RestClientResponseException e) {
            if (invocation.getMethod().getReturnType() != ResponseEntity.class) {
                throw e;
            }
            HttpHeaders headers = e.getResponseHeaders();
            MockClientHttpResponse response = new MockClientHttpResponse(e.getResponseBodyAsByteArray(), e.getStatusCode());
            if (headers != null) {
                BootHttpHeaders.copy(headers, response.getHeaders());
            }
            return new ResponseEntity<>(extractor.extractData(response),
                    BootHttpHeaders.asMultiValueMap(headers == null ? new HttpHeaders() : headers),
                    e.getStatusCode());
        }
    }
}