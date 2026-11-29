package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import io.github.dimkich.integration.testing.web.config.ExcludedFieldsProperties;
import io.github.dimkich.integration.testing.web.config.ExcludedFieldsResolver;
import io.github.dimkich.integration.testing.web.config.HttpEndpoint;
import io.github.dimkich.integration.testing.web.config.WebConfiguration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * Matches an incoming request against compiled stub criteria. The registry narrows candidates by
 * path and compiles the criteria of every stub once, so matching only compares values. Fallback
 * stubs (AntPath, empty path or absent URL) are additionally checked against the request path here.
 * An omitted part accepts any actual value.
 */
@RequiredArgsConstructor
public class WebStubMatcher {
    private final MultiValueMatcher values;
    private final StubBodyMatcher bodyMatcher;
    private final ExcludedFieldsResolver excludedFields;
    private final WebConfiguration configuration;

    /**
     * Checks whether the request matches the stub criteria.
     *
     * @param criteria compiled stub criteria
     * @param exchange request and its routing context
     * @return {@code true} when the server name, method, path, query, headers and body match
     */
    boolean matches(WebStubCriteria criteria, WebExchange exchange) {
        if (StringUtils.hasText(criteria.name())
                && !criteria.name().equals(exchange.serverName())) {
            return false;
        }
        return matchesMethod(criteria, exchange)
                && matchesPath(criteria, exchange)
                && matchesQuery(criteria, exchange)
                && matchesHeaders(criteria, exchange)
                && bodyMatcher.matches(criteria.body(), exchange);
    }

    /**
     * Compares request headers after applying the {@code excluded-fields.headers} of the endpoint.
     * Excluded headers are ignored on both sides of the comparison, so a header that is declared
     * in the stub only because it comes from the transport does not prevent a match.
     *
     * @param criteria compiled stub criteria
     * @param exchange current request
     * @return {@code true} when the non-excluded headers match
     */
    private boolean matchesHeaders(WebStubCriteria criteria, WebExchange exchange) {
        Map<String, List<String>> declared = criteria.headers();
        if (declared == null) {
            return true;
        }
        HttpEndpoint endpoint = exchange.endpoint();
        ExcludedFieldsProperties excluded = endpoint == null ? null : endpoint.excludedFields();
        if (excluded == null) {
            excluded = configuration.excludedFields();
        }
        if (excluded == null || excluded.getHeaders() == null || excluded.getHeaders().isEmpty()) {
            return values.matches(declared, exchange.requestHeaders()::getAll);
        }
        FieldExclusionTree tree = excludedFields.headerTree(excluded);
        HttpHeaders expected = toHeaders(declared);
        HttpHeaders actualHeaders = new HttpHeaders();
        exchange.requestHeaders().forEach(entry -> actualHeaders.add(entry.getKey(), entry.getValue()));
        Map<String, List<String>> expectedValues = BootHttpHeaders.toMap(expected);
        Map<String, List<String>> actualValues = BootHttpHeaders.toMap(actualHeaders);
        tree.process(expectedValues);
        tree.process(actualValues);
        return values.matches(expectedValues, actualValues::get);
    }

    private static HttpHeaders toHeaders(Map<String, List<String>> source) {
        HttpHeaders headers = new HttpHeaders();
        source.forEach((name, values) -> {
            if (values != null) {
                headers.addAll(name, values);
            }
        });
        return headers;
    }

    private boolean matchesMethod(WebStubCriteria criteria, WebExchange exchange) {
        return !StringUtils.hasText(criteria.method())
                || criteria.method().equalsIgnoreCase(exchange.methodName());
    }

    private boolean matchesPath(WebStubCriteria criteria, WebExchange exchange) {
        return criteria.path() == null || criteria.path().matches(exchange.path());
    }

    private boolean matchesQuery(WebStubCriteria criteria, WebExchange exchange) {
        Map<String, List<String>> expected = criteria.query();
        return expected == null || values.matches(expected, exchange.queryParameters()::get);
    }
}
