package io.github.dimkich.integration.testing.web.client.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.serde.BeanResolver;
import io.github.dimkich.integration.testing.web.EnableTestWeb;
import io.github.dimkich.integration.testing.web.client.ClientTransports;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.client.TestHttpClientCustomizer;
import io.github.dimkich.integration.testing.web.client.TestHttpClientMapperCustomizer;
import io.github.dimkich.integration.testing.web.client.TestHttpClientSettings;
import io.github.dimkich.integration.testing.web.config.WebConfiguration;
import io.github.dimkich.integration.testing.web.config.WebExclusions;
import io.github.dimkich.integration.testing.web.config.WebTestSettings;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.core.env.Environment;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Factory bean that creates {@link TestHttpClient} beans declared by
 * {@link EnableTestWeb.HttpClient}.
 * <p>
 * The class is imported as a regular bean, so its bean name is the fully qualified class name.
 * {@link TestHttpClientConfig.ClientConfig} relies on that stable name when it registers client
 * bean definitions with factory methods.
 */
@RequiredArgsConstructor
class TestHttpClientFactory {
    private final WebTestSettings settings;
    private final Environment environment;
    private final WebExclusions exclusions;
    private final WebConfiguration configuration;
    private final ObjectProvider<MockMvc> mockMvc;
    private final ObjectProvider<TestHttpClientCustomizer> customizers;
    private final ObjectProvider<TestHttpClientMapperCustomizer> mapperCustomizers;
    private final AutowireCapableBeanFactory beanFactory;

    TestHttpClient createClient(String name) {
        EnableTestWeb.HttpClient declaration = TestHttpClientNames.find(settings.httpClients(), name);
        return create(name, true, declaration.baseUrl(), declaration.objectMapperRef());
    }

    TestHttpClient createDisabledClient() {
        return create(TestHttpClientNames.DEFAULT_BEAN_NAME, false, "", "");
    }

    private TestHttpClient create(String name, boolean enabled, String baseUrl, String objectMapperRef) {
        ObjectMapper objectMapper = TestHttpClientMapper.create(objectMapperRef,
                new BeanResolver(beanFactory), mapperCustomizers.orderedStream().toList());
        ClientTransports transports = settings.embedded()
                ? ClientTransports.embedded(configuration.client().requestTimeout())
                : ClientTransports.mockMvc(mockMvc::getIfAvailable);
        TestHttpClientSettings clientSettings = new TestHttpClientSettings(name, enabled, settings.embedded(),
                baseUrl, environment, objectMapper, customizers.orderedStream().toList(),
                exclusions.headerTree(), exclusions.bodyTree(), transports);
        return new TestHttpClient(clientSettings);
    }
}
