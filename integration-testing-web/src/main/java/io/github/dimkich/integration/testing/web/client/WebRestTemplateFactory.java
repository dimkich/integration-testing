package io.github.dimkich.integration.testing.web.client;

import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import lombok.experimental.UtilityClass;
import org.springframework.boot.web.client.RestTemplateCustomizer;
import org.springframework.core.env.Environment;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.Collection;
import java.util.function.Supplier;

/**
 * Builds {@code RestTemplate} beans for tests of the web module.
 * <p>
 * In an embedded servlet environment the factory sends real HTTP requests. In the {@code MOCK} web
 * environment it dispatches requests through {@link MockMvc}, including {@code multipart/form-data}
 * requests handled by {@link MockMvcClientHttpRequestMultipartFactory}.
 * <p>
 * The factory resolves relative request URLs against the base URL. When no explicit base URL is
 * set, the factory uses the base URL of the test application, so a relative URL works out of the
 * box in both environments.
 */
@UtilityClass
public final class WebRestTemplateFactory {

    /**
     * Creates a template bound to the test web environment.
     *
     * @param baseUrl     base URL used to resolve relative request URLs, may be empty and may
     *                    contain placeholders, which are resolved when a request is sent; when
     *                    empty, the application base URL is used
     * @param embedded    whether the application runs in an embedded servlet container
     * @param environment test environment used to resolve the base URL
     * @param mockMvc     supplier of the test {@link MockMvc}; not used in an embedded environment
     * @param customizers    customizers applied before the test request factory is installed
     * @param excludedHeaders fields excluded from response headers before the test compares them
     * @param excludedBody    fields excluded from response bodies before the test compares them
     * @return configured template
     */
    public static RestTemplate create(String baseUrl, boolean embedded, Environment environment,
                                      Supplier<MockMvc> mockMvc,
                                      Collection<RestTemplateCustomizer> customizers,
                                      FieldExclusionTree excludedHeaders,
                                      FieldExclusionTree excludedBody) {
        RestTemplate restTemplate = new ExcludingRestTemplate(excludedHeaders, excludedBody);
        if (embedded) {
            restTemplate.setRequestFactory(new JdkClientHttpRequestFactory());
        }
        customizers.forEach(customizer -> customizer.customize(restTemplate));
        ClientHttpRequestFactory factory = embedded
                ? restTemplate.getRequestFactory()
                : new MockMvcClientHttpRequestMultipartFactory(mockMvc.get());
        restTemplate.setRequestFactory((uri, method) ->
                factory.createRequest(baseUri(baseUrl, embedded, environment).resolve(uri), method));
        return restTemplate;
    }

    private static URI baseUri(String baseUrl, boolean embedded, Environment environment) {
        return WebBaseUris.resolveRequired(baseUrl, embedded, environment, "test RestTemplate");
    }
}
