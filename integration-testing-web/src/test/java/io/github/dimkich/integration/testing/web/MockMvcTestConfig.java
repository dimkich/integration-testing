package io.github.dimkich.integration.testing.web;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Creates a {@code MockMvc} bean without {@code @AutoConfigureMockMvc}, whose package differs
 * between Spring Boot 3 and 4. Boot customizers, including the local port adapter, are applied
 * explicitly through {@link BootMockMvcCustomizers}.
 */
@TestConfiguration
public class MockMvcTestConfig {

    @Bean
    MockMvc mockMvc(WebApplicationContext context, ListableBeanFactory beanFactory) {
        ConfigurableMockMvcBuilder<?> builder = MockMvcBuilders.webAppContextSetup(context);
        int applied = BootMockMvcCustomizers.applyAll(builder, beanFactory);
        if (applied == 0) {
            throw new IllegalStateException("No MockMvcBuilderCustomizer beans found");
        }
        return builder.build();
    }
}
