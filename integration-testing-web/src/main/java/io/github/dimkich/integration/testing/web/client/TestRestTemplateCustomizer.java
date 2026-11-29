package io.github.dimkich.integration.testing.web.client;

import org.springframework.web.client.RestTemplate;

/**
 * Applies a customization to a {@code RestTemplate} created for a test.
 * <p>
 * Spring Boot keeps {@code RestTemplateCustomizer} beans in different packages on different
 * lines, so the test templates use this type-independent view. Customizers declared in the test
 * context are adapted to this interface.
 */
@FunctionalInterface
public interface TestRestTemplateCustomizer {

    /**
     * Customizes the template before the test request factory is installed.
     *
     * @param restTemplate template to customize
     */
    void customize(RestTemplate restTemplate);
}
