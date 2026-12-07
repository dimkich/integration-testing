package io.github.dimkich.integration.testing.redis.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerRegistrar;
import io.github.dimkich.integration.testing.redis.EnableTestRedis;
import io.github.dimkich.integration.testing.redis.config.RedisConnectionBaseProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the Redis named container provider in the Spring Cloud bootstrap phase.
 * <p>
 * The core {@link NamedContainerRegistrar} discovers connections, binds their settings and
 * registers one {@code GenericContainer} bean per containerized connection. The Redis-specific
 * startup and endpoint publication live in {@link RedisContainerProvider}.
 * <p>
 * Containers are registered only when the test class is annotated with {@link EnableTestRedis}.
 * Connection settings are read from {@code bootstrap.yml} (or {@code bootstrap-<profile>.yml}),
 * because Spring Cloud creates the bootstrap environment before {@code application.yml} is loaded.
 * The full {@code RedisProperties} binding happens later in the main context from the merged
 * bootstrap properties.
 */
@Configuration
public class RedisContainerBootstrapConfig {

    /**
     * Registers the Redis connection registrar as a static bean so the configuration class itself
     * is not instantiated early as a {@code BeanDefinitionRegistryPostProcessor}.
     *
     * @return connection registrar
     */
    @Bean
    public static NamedContainerRegistrar<RedisConnectionBaseProperties> redisContainerRegistrar() {
        return new NamedContainerRegistrar<>(new RedisContainerProvider(), EnableTestRedis.class);
    }
}
