package io.github.dimkich.integration.testing.postgresql.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerRegistrar;
import io.github.dimkich.integration.testing.postgresql.EnableTestPostgreSQL;
import io.github.dimkich.integration.testing.postgresql.config.PostgresConnectionBaseProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the PostgreSQL named container provider in the Spring Cloud bootstrap phase.
 * <p>
 * The core {@link NamedContainerRegistrar} discovers connections, binds their settings and
 * registers one {@code GenericContainer} bean per containerized connection. The PostgreSQL-specific
 * startup and endpoint publication live in {@link PostgresContainerProvider}.
 * <p>
 * Containers are registered only when the test class is annotated with
 * {@link EnableTestPostgreSQL}. Connection settings are read from {@code bootstrap.yml} (or
 * {@code bootstrap-<profile>.yml}), because Spring Cloud creates the bootstrap environment before
 * {@code application.yml} is loaded. The full {@code PostgresProperties} binding happens later in
 * the main context from the merged bootstrap properties.
 */
@Configuration
public class PostgresContainerBootstrapConfig {

    /**
     * Registers the PostgreSQL connection registrar as a static bean so the configuration class
     * itself is not instantiated early as a {@code BeanDefinitionRegistryPostProcessor}.
     *
     * @return connection registrar
     */
    @Bean
    public static NamedContainerRegistrar<PostgresConnectionBaseProperties> postgresContainerRegistrar() {
        return new NamedContainerRegistrar<>(new PostgresContainerProvider(), EnableTestPostgreSQL.class);
    }
}
