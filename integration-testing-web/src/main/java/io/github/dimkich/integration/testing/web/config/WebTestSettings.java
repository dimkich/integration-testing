package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.web.EnableTestWeb;

import java.util.List;

/**
 * Immutable web configuration of one test class, read from {@link EnableTestWeb} before the context
 * is refreshed. Configuration classes inject this bean instead of reading a static holder, so the
 * web module does not depend on JUnit callback ordering.
 *
 * @param openApis       declared OpenAPI clients
 * @param restTemplates  declared plain REST templates
 * @param httpClients    declared test HTTP clients
 * @param embedded       whether the test runs in an embedded servlet container
 */
public record WebTestSettings(List<EnableTestWeb.OpenApi> openApis,
                              List<EnableTestWeb.RestTemplate> restTemplates,
                              List<EnableTestWeb.HttpClient> httpClients,
                              boolean embedded) {
}
