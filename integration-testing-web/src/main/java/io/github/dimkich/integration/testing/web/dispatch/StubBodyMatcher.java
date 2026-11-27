package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.comparison.ObjectComparisonService;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.web.config.ExcludedFieldsResolver;
import io.github.dimkich.integration.testing.web.config.FieldExclusions;
import io.github.dimkich.integration.testing.web.config.HttpEndpoint;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Type;
import java.nio.ByteBuffer;

/**
 * Compares a configured request body with the actual one: the body is deserialized with the
 * endpoint converter and compared by the common comparison service.
 */
@Slf4j
@RequiredArgsConstructor
public class StubBodyMatcher {

    private final ObjectComparisonService comparisonService;
    private final WebSerdeResolver serdeResolver;
    private final ExcludedFieldsResolver excludedFields;

    /**
     * Checks whether the actual request body matches the configured one.
     *
     * @param expected configured body, or {@code null} to skip body matching
     * @param exchange request and its routing context
     * @return {@code true} when the body matches
     * @throws IllegalStateException when the endpoint has no deserializer configured
     */
    public boolean matches(Object expected, WebExchange exchange) {
        if (expected == null) {
            return true;
        }
        String method = exchange.methodName();
        String path = exchange.path();
        HttpEndpoint endpoint = exchange.endpoint();
        StandardSerdeProperties request = WebSerdeInference.request(exchange,
                endpoint == null ? null : endpoint.request(), expected);
        Type targetClass = request.getTargetClass();
        if (targetClass instanceof Class<?> target && !target.isInstance(expected)) {
            throw new IllegalStateException("Request body of " + method + " " + path + " on server ["
                    + exchange.serverName() + "] is declared as " + expected.getClass().getName()
                    + " but target-class is " + target.getName());
        }
        try {
            ByteBuffer body = exchange.body();
            Object actual = serdeResolver.deserialize(request,
                    body == null ? ByteBuffer.allocate(0) : body, targetClass);
            FieldExclusions.processBody(excludedFields.bodyTree(endpoint == null ? null
                    : endpoint.excludedFields()), actual);
            return comparisonService.isEquals(actual, expected);
        } catch (Exception e) {
            log.debug("Request body does not match web stub [{}] {} {}", exchange.serverName(), method,
                    path, e);
            return false;
        }
    }
}
