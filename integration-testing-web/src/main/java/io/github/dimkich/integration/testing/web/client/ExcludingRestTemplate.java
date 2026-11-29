package io.github.dimkich.integration.testing.web.client;

import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import io.github.dimkich.integration.testing.web.config.FieldExclusions;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.web.client.RequestCallback;
import org.springframework.web.client.ResponseExtractor;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code RestTemplate} that applies configured field exclusions to responses before the test
 * compares them.
 * <p>
 * Response headers are cleaned when the response is received. The body is cleaned after the
 * response extractor has converted it, so the exclusions work for typed bodies,
 * {@link ResponseEntity} values and {@code REST} calls that return without a body.
 * {@link HttpHeaders} and the set of allowed methods returned by {@code OPTIONS} are not bodies
 * and are left intact.
 */
final class ExcludingRestTemplate extends RestTemplate {
    private final FieldExclusionTree excludedHeaders;
    private final FieldExclusionTree excludedBody;

    ExcludingRestTemplate(FieldExclusionTree excludedHeaders, FieldExclusionTree excludedBody) {
        this.excludedHeaders = excludedHeaders;
        this.excludedBody = excludedBody;
    }

    @Override
    protected void handleResponse(@NonNull URI url, @NonNull HttpMethod method,
                                 @NonNull ClientHttpResponse response) throws IOException {
        Map<String, List<String>> headers = BootHttpHeaders.toMap(response.getHeaders());
        excludedHeaders.process(headers);
        BootHttpHeaders.replace(response.getHeaders(), headers);
        super.handleResponse(url, method, response);
    }

    @Override
    protected <T> T doExecute(@NonNull URI url, @Nullable String uriTemplate,
                              @Nullable HttpMethod method,
                              @Nullable RequestCallback requestCallback,
                              @Nullable ResponseExtractor<T> responseExtractor) {
        ResponseExtractor<T> wrapped = responseExtractor == null ? null : response -> {
            T result = responseExtractor.extractData(response);
            processBody(result);
            return result;
        };
        return super.doExecute(url, uriTemplate, method, requestCallback, wrapped);
    }

    private void processBody(Object result) {
        if (result instanceof ResponseEntity<?> response) {
            FieldExclusions.processBody(excludedBody, response.getBody());
        } else if (!(result instanceof HttpHeaders) && !isAllowedMethods(result)) {
            FieldExclusions.processBody(excludedBody, result);
        }
    }

    private static boolean isAllowedMethods(Object result) {
        return result instanceof Set<?> methods
                && methods.stream().allMatch(HttpMethod.class::isInstance);
    }
}
