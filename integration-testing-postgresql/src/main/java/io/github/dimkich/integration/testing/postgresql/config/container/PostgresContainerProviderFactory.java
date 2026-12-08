package io.github.dimkich.integration.testing.postgresql.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviderFactory;
import io.github.dimkich.integration.testing.postgresql.EnableTestPostgreSQL;

/**
 * Registers the PostgreSQL container provider for the pre-Spring probe.
 */
public class PostgresContainerProviderFactory implements NamedContainerProviderFactory {

    @Override
    public Class<EnableTestPostgreSQL> getActivationAnnotation() {
        return EnableTestPostgreSQL.class;
    }

    @Override
    public NamedContainerProvider<?> createProvider() {
        return new PostgresContainerProvider();
    }
}
