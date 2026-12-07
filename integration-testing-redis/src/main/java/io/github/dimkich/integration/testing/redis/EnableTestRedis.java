package io.github.dimkich.integration.testing.redis;

import io.github.dimkich.integration.testing.IntegrationTesting;
import io.github.dimkich.integration.testing.redis.config.RedisConfig;
import org.springframework.context.annotation.Import;

import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Enables Redis integration testing support for a test class.
 * <p>
 * This annotation performs the following functions:
 * <ul>
 *     <li>Inherits the {@link io.github.dimkich.integration.testing.IntegrationTesting}
 *         meta-annotation, which initializes the core integration testing infrastructure
 *         (e.g., {@link io.github.dimkich.integration.testing.execution.junit.JunitExtension}).</li>
 *     <li>Imports the {@link io.github.dimkich.integration.testing.redis.config.RedisConfig}
 *         configuration, which sets up the Redis testing infrastructure (codecs, data schemas,
 *         replication, and in-memory storage).</li>
 *     <li>Activates the Redis containers declared under
 *         {@code integration.testing.redis.connections}: the containers are started by
 *         {@link io.github.dimkich.integration.testing.redis.config.container.RedisContainerBootstrapConfig}
 *         during the Spring Cloud bootstrap phase. Without this annotation the containers are not
 *         started even when the connections are configured.</li>
 *     <li>Awaits replication after initialization and after each test action through the
 *         wait-completion subsystem, so snapshots and diffs are read from a caught-up replica.</li>
 * </ul>
 * <p>
 * This annotation should be used on test classes that require interaction with Redis
 * within an integration testing context.
 *
 * @see io.github.dimkich.integration.testing.redis.config.RedisConfig
 * @see io.github.dimkich.integration.testing.IntegrationTesting
 */
@Inherited
@Target(TYPE)
@Retention(RUNTIME)
@IntegrationTesting
@Import({RedisConfig.class})
public @interface EnableTestRedis {
}
