package io.github.dimkich.integration.testing.web.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import org.springframework.core.env.Environment;

import java.util.List;

/**
 * Settings of one {@link TestHttpClient}.
 * <p>
 * The record groups the dependencies and flags of a client, so the client constructor takes one
 * value object instead of a long parameter list. A client is created by the test HTTP client
 * factory from one {@code @EnableTestWeb.HttpClient} declaration.
 *
 * @param name            bean name of the client
 * @param enabled         whether the client was declared by the test
 * @param embedded        whether the application runs in an embedded servlet container
 * @param baseUrl         origin of the system under test, may be empty and may contain placeholders
 * @param environment     test environment used to resolve the base URL lazily
 * @param objectMapper    mapper used for JSON payloads and SSE/WebSocket data
 * @param customizers     customizers of outgoing request headers
 * @param excludedHeaders headers excluded from responses before the test compares them
 * @param excludedBody    body fields excluded from responses before the test compares them
 * @param transports      HTTP and streaming transports of the current web environment
 */
public record TestHttpClientSettings(String name, boolean enabled, boolean embedded, String baseUrl,
                                     Environment environment, ObjectMapper objectMapper,
                                     List<TestHttpClientCustomizer> customizers,
                                     FieldExclusionTree excludedHeaders, FieldExclusionTree excludedBody,
                                     ClientTransports transports) {
}
