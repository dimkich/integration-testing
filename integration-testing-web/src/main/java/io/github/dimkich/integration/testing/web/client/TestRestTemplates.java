package io.github.dimkich.integration.testing.web.client;

import io.github.dimkich.integration.testing.web.boot.BootRestTemplateCustomizers;
import io.github.dimkich.integration.testing.web.config.WebExclusions;
import io.github.dimkich.integration.testing.web.config.WebTestSettings;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;

/**
 * Creates {@code RestTemplate} beans bound to the test web environment. Plain REST templates
 * declared by {@code @EnableTestWeb.RestTemplate} and templates of OpenAPI clients are built by
 * the same code, so customizers and excluded fields are applied consistently.
 */
@RequiredArgsConstructor
public class TestRestTemplates {
    private final Environment environment;
    private final WebTestSettings settings;
    private final ObjectProvider<MockMvc> mockMvc;
    private final ListableBeanFactory beanFactory;
    private final WebExclusions exclusions;

    /**
     * Creates a template with the given base URL.
     *
     * @param basePath base URL used to resolve relative request URLs; when empty, the base URL of
     *                 the application under test is used
     * @return configured template
     */
    public RestTemplate create(String basePath) {
        return WebRestTemplateFactory.create(basePath, settings.embedded(), environment,
                mockMvc::getObject, BootRestTemplateCustomizers.resolve(beanFactory),
                exclusions.headerTree(), exclusions.bodyTree());
    }
}
