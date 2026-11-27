package io.github.dimkich.integration.testing.web.client;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Adjusts the mapper used by a test HTTP client for JSON payloads and streaming data. The method is
 * called once when the client is created, after {@code objectMapperRef} has been resolved.
 * <p>
 * The mapper may be shared with other components of the test context. Return {@code mapper.copy()}
 * with the required settings instead of changing the given instance. Customizers are applied in bean
 * order; the result of one call becomes the input of the next.
 */
@FunctionalInterface
public interface TestHttpClientMapperCustomizer {
    /**
     * Adjusts the mapper of one client.
     *
     * @param mapper mapper resolved for the client
     * @return mapper to use, never {@code null}
     */
    ObjectMapper customize(ObjectMapper mapper);
}
