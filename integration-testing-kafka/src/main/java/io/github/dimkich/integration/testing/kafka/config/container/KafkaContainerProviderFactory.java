package io.github.dimkich.integration.testing.kafka.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import io.github.dimkich.integration.testing.container.NamedContainerProviderFactory;
import io.github.dimkich.integration.testing.kafka.EnableTestKafka;

/**
 * Registers the Kafka container provider for the pre-Spring probe.
 */
public class KafkaContainerProviderFactory implements NamedContainerProviderFactory {

    @Override
    public Class<EnableTestKafka> getActivationAnnotation() {
        return EnableTestKafka.class;
    }

    @Override
    public NamedContainerProvider<?> createProvider() {
        return new KafkaContainerProvider();
    }
}
