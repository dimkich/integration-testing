package io.github.dimkich.integration.testing.kafka.config;

import io.github.dimkich.integration.testing.kafka.config.container.KafkaContainerProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

/**
 * Connection settings available before the application context is refreshed: the broker address
 * and the optional container.
 * <p>
 * The serde settings are inherited from {@link TopicProperties}; they are usually configured in
 * {@code application.yml} and are not needed during the container bootstrap. A connection starts
 * its own container by default when the test uses {@code @EnableTestKafka}. A configured
 * {@code bootstrap-servers} points the connection to an external broker, while a {@code container}
 * block overrides the container settings or disables the container with {@code enabled=false}.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class KafkaConnectionBaseProperties extends TopicProperties {

    /** Broker address: a single {@code host:port} or a comma-separated list. */
    private String bootstrapServers;

    /** Container of this connection; {@code null} means the default container. */
    private KafkaContainerProperties container;

    /**
     * Returns whether the connection uses an embedded container.
     * <p>
     * A {@code container} block decides on its own: it is active unless {@code enabled=false}.
     * Without the block, the connection is containerized unless an external
     * {@code bootstrap-servers} is configured.
     *
     * @return {@code true} when the connection uses a container
     */
    public boolean isContainerized() {
        if (container != null) {
            return container.isEnabled();
        }
        return !StringUtils.hasText(bootstrapServers);
    }

    /**
     * Validates that an external connection has a broker address.
     *
     * @param name connection name used in error messages
     * @throws IllegalStateException when the address is missing
     */
    public void validateExternal(String name) {
        if (!StringUtils.hasText(bootstrapServers)) {
            throw new IllegalStateException("Kafka connection '" + name + "' has no bootstrap-servers: set "
                    + "integration.testing.kafka.connections." + name
                    + ".bootstrap-servers or declare a container");
        }
    }
}
