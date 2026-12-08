package io.github.dimkich.integration.testing.redis.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviderFactory;
import io.github.dimkich.integration.testing.redis.EnableTestRedis;

/**
 * Registers the Redis container provider for the pre-Spring probe.
 */
public class RedisContainerProviderFactory implements NamedContainerProviderFactory {

    @Override
    public Class<EnableTestRedis> getActivationAnnotation() {
        return EnableTestRedis.class;
    }

    @Override
    public NamedContainerProvider<?> createProvider() {
        return new RedisContainerProvider();
    }
}
