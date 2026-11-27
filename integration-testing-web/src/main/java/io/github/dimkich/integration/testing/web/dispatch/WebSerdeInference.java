package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.web.stub.WebStubResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;

/**
 * Resolves the effective serde configuration of an HTTP body. An explicitly configured source
 * ({@code type} or {@code bean-ref}) always wins; otherwise the format is inferred from the
 * {@code Content-Type} header. For requests the target type falls back to the class of the body
 * declared in the stub, so {@code request.target-class} is optional.
 */
@Slf4j
@UtilityClass
final class WebSerdeInference {
    /**
     * Resolves the serde configuration used to read an incoming request body.
     *
     * @param exchange   request and its routing context
     * @param configured endpoint request configuration, may be {@code null}
     * @param expected   body declared in the stub
     * @return effective configuration
     * @throws IllegalStateException when the endpoint is not declared or the format cannot be
     *                               determined
     */
    static StandardSerdeProperties request(WebExchange exchange, StandardSerdeProperties configured,
                                           Object expected) {
        String method = exchange.methodName();
        String path = exchange.path();
        if (configured == null && exchange.endpoint() == null) {
            throw noDeserializer(exchange);
        }
        String contentType = exchange.header(HttpHeaderNames.CONTENT_TYPE);
        String inferredType = hasSource(configured) ? null : WebContentType.provider(contentType);
        if (!hasSource(configured) && inferredType == null) {
            throw new IllegalStateException("No HTTP deserializer configured for " + method + " " + path
                    + " on server [" + exchange.serverName() + "]: request Content-Type ["
                    + contentType + "] is not recognized; configure request.type explicitly");
        }
        if (inferredType != null) {
            log.debug("Inferred request serde provider [{}] from Content-Type [{}] for {} {} on server [{}]",
                    inferredType, contentType, method, path, exchange.serverName());
        }
        StandardSerdeProperties.StandardSerdePropertiesBuilder builder = configured == null
                ? StandardSerdeProperties.builder() : configured.toBuilder();
        if (inferredType != null) {
            builder.type(inferredType);
        }
        builder.targetClass(target(configured, expected));
        return builder.build();
    }

    /**
     * Resolves the serde configuration used to write a stubbed response body.
     *
     * @param exchange   current request
     * @param configured endpoint response configuration, may be {@code null}
     * @param response   configured stub response
     * @return effective configuration
     * @throws IllegalStateException when the format cannot be determined
     */
    static StandardSerdeProperties response(WebExchange exchange, StandardSerdeProperties configured,
                                            WebStubResponse response) {
        if (hasSource(configured)) {
            return configured;
        }
        String method = exchange.methodName();
        String path = exchange.path();
        String contentType = firstHeader(response.getHeaders(), HttpHeaderNames.CONTENT_TYPE.toString());
        String inferredType = WebContentType.provider(contentType);
        if (inferredType == null) {
            throw new IllegalStateException("No HTTP serializer configured for " + method + " " + path
                    + " on server [" + exchange.serverName() + "]: response Content-Type ["
                    + contentType + "] is not recognized; configure response.type explicitly");
        }
        log.debug("Inferred response serde provider [{}] from Content-Type [{}] for {} {} on server [{}]",
                inferredType, contentType, method, path, exchange.serverName());
        StandardSerdeProperties.StandardSerdePropertiesBuilder builder = configured == null
                ? StandardSerdeProperties.builder() : configured.toBuilder();
        builder.type(inferredType);
        return builder.build();
    }

    private static boolean hasSource(StandardSerdeProperties properties) {
        return properties != null
                && (StringUtils.hasText(properties.getType()) || StringUtils.hasText(properties.getBeanRef()));
    }

    private static Type target(StandardSerdeProperties configured, Object expected) {
        if (configured != null && configured.getTargetClass() != null) {
            return configured.getTargetClass();
        }
        return expected.getClass();
    }

    private static String firstHeader(Map<String, List<String>> headers, String name) {
        if (headers == null) {
            return null;
        }
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (name.equalsIgnoreCase(entry.getKey())) {
                List<String> values = entry.getValue();
                return values == null || values.isEmpty() ? null : values.get(0);
            }
        }
        return null;
    }

    private static IllegalStateException noDeserializer(WebExchange exchange) {
        return new IllegalStateException("No HTTP deserializer configured for "
                + exchange.methodName() + " " + exchange.path()
                + " on server [" + exchange.serverName() + "]");
    }
}
