package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.web.boot.BootMockMvcCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Prepares {@code MockMvc} for requests that carry an explicit local port. The server port is
 * not available in the {@code MOCK} environment, so requests would otherwise be built with a
 * port of {@code -1}.
 * <p>
 * The Boot customizer interface moved between Spring Boot 3 and 4; {@link BootMockMvcCustomizer}
 * registers an adapter for the active line.
 */
@Configuration
@ConditionalOnClass(MockMvc.class)
@Import(BootMockMvcCustomizer.class)
public class WebMockMvcConfig {
}
