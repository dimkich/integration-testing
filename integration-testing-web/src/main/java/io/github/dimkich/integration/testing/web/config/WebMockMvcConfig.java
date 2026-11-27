package io.github.dimkich.integration.testing.web.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;
import org.springframework.test.web.servlet.setup.MockMvcConfigurer;
import org.springframework.web.context.WebApplicationContext;

/**
 * Prepares {@code MockMvc} for requests that carry an explicit local port. The server port is
 * not available in the {@code MOCK} environment, so requests would otherwise be built with a
 * port of {@code -1}.
 */
@Configuration
@ConditionalOnClass({MockMvc.class, MockMvcBuilderCustomizer.class})
public class WebMockMvcConfig {

    /**
     * Sets the local port of a request to its server port.
     *
     * @return MockMvc customizer
     */
    @Bean
    MockMvcBuilderCustomizer portCustomizer() {
        return builder -> builder.apply(new MockMvcConfigurer() {
            @Override
            @SuppressWarnings("NullableProblems")
            public RequestPostProcessor beforeMockMvcCreated(ConfigurableMockMvcBuilder<?> builder, WebApplicationContext context) {
                return request -> {
                    request.setLocalPort(request.getServerPort());
                    return request;
                };
            }
        });
    }
}
