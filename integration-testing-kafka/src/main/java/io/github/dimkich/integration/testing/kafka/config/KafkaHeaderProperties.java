package io.github.dimkich.integration.testing.kafka.config;

import io.github.dimkich.integration.testing.serde.SerdeRoleCollector;
import io.github.dimkich.integration.testing.serde.properties.BeanRefProperties;
import io.github.dimkich.integration.testing.serde.properties.ClassRefProperties;
import io.github.dimkich.integration.testing.serde.properties.ProviderProperties;

import java.util.Map;

/**
 * Serde contract of the Kafka {@code headers} component: the core source interfaces
 * ({@link ProviderProperties}, {@link BeanRefProperties}, {@link ClassRefProperties})
 * without {@code BinaryEnvelopeProperties}. Binary envelopes are a key/value feature and
 * are not part of the header contract.
 */
public interface KafkaHeaderProperties extends ProviderProperties, BeanRefProperties, ClassRefProperties {

    /**
     * Returns the native Kafka {@code configure(Map)} properties for a fully qualified class
     * name source.
     *
     * @return the properties map, may be {@code null}
     */
    Map<String, Object> getProperties();

    @Override
    default void reportRoles(SerdeRoleCollector collector) {
        BeanRefProperties.super.reportRoles(collector);
        ProviderProperties.super.reportRoles(collector);
        ClassRefProperties.super.reportRoles(collector);
        if (getProperties() != null) {
            collector.addTypeOption("properties");
        }
    }
}
