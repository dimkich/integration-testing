package io.github.dimkich.integration.testing.s3;

import io.github.dimkich.integration.testing.IntegrationTesting;
import io.github.dimkich.integration.testing.s3.config.S3Config;
import org.springframework.context.annotation.Import;

import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Enables S3-compatible storage testing support for a test class.
 * <p>
 * The annotation registers the core integration testing infrastructure and imports
 * {@link S3Config}. It also activates the S3 containers for connections declared under
 * {@code integration.testing.s3.connections}: the containers are started by
 * {@link io.github.dimkich.integration.testing.s3.config.container.S3ContainerBootstrapConfig}
 * during the Spring Cloud bootstrap phase, and the MinIO preset is used by default. Without
 * this annotation the containers are not started even when the connections are configured.
 */
@Inherited
@Target(TYPE)
@Retention(RUNTIME)
@IntegrationTesting
@Import(S3Config.class)
public @interface EnableTestS3 {
}
