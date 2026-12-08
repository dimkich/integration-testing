package io.github.dimkich.integration.testing.s3.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviderFactory;
import io.github.dimkich.integration.testing.s3.EnableTestS3;

/**
 * Registers the S3 container provider for the pre-Spring probe.
 */
public class S3ContainerProviderFactory implements NamedContainerProviderFactory {

    @Override
    public Class<EnableTestS3> getActivationAnnotation() {
        return EnableTestS3.class;
    }

    @Override
    public NamedContainerProvider<?> createProvider() {
        return new S3ContainerProvider();
    }
}
