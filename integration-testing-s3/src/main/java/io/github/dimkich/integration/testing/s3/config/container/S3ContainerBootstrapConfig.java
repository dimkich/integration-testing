package io.github.dimkich.integration.testing.s3.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerRegistrar;
import io.github.dimkich.integration.testing.s3.EnableTestS3;
import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionBaseProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3Properties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the S3 named container provider in the Spring Cloud bootstrap phase.
 * <p>
 * The core {@link NamedContainerRegistrar} discovers connections, binds their settings and
 * registers one {@code GenericContainer} bean per containerized connection. The S3-specific
 * startup and endpoint publication live in {@link S3ContainerProvider}.
 * <p>
 * Containers are registered only when the test class is annotated with {@link EnableTestS3}.
 * Connection settings are read from {@code bootstrap.yml} (or {@code bootstrap-<profile>.yml}),
 * because Spring Cloud creates the bootstrap environment before {@code application.yml} is loaded.
 * The full {@link S3Properties} binding happens later in the main context from the merged
 * bootstrap properties.
 */
@Configuration
public class S3ContainerBootstrapConfig {

    /**
     * Registers the S3 connection registrar as a static bean so the configuration class itself
     * is not instantiated early as a {@code BeanDefinitionRegistryPostProcessor}.
     *
     * @return connection registrar
     */
    @Bean
    public static NamedContainerRegistrar<S3ConnectionBaseProperties> s3ContainerRegistrar() {
        return new NamedContainerRegistrar<>(new S3ContainerProvider(), EnableTestS3.class);
    }
}
