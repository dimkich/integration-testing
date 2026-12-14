package io.github.dimkich.integration.testing.zookeeper;

import io.github.dimkich.integration.testing.IntegrationTesting;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConfig;
import org.springframework.context.annotation.Import;

import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Enables ZooKeeper integration testing support for a test class.
 * <p>
 * The annotation inherits {@link IntegrationTesting} and imports {@link ZookeeperConfig}.
 * Connections declared under {@code integration.testing.zookeeper.connections} are started by
 * the pre-Spring container probe when this annotation is present; without it no ZooKeeper
 * container is started even when connections are configured.
 *
 * @see ZookeeperConfig
 */
@Inherited
@Target(TYPE)
@Retention(RUNTIME)
@IntegrationTesting
@Import(ZookeeperConfig.class)
public @interface EnableTestZookeeper {
}
