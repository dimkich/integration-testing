package io.github.dimkich.integration.testing.zookeeper.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviderFactory;
import io.github.dimkich.integration.testing.zookeeper.EnableTestZookeeper;

/**
 * Registers the ZooKeeper container provider for the pre-Spring probe.
 */
public class ZookeeperContainerProviderFactory implements NamedContainerProviderFactory {

    @Override
    public Class<EnableTestZookeeper> getActivationAnnotation() {
        return EnableTestZookeeper.class;
    }

    @Override
    public NamedContainerProvider<?> createProvider() {
        return new ZookeeperContainerProvider();
    }
}
