package io.github.dimkich.integration.testing.kafka.config.container;

import io.github.dimkich.integration.testing.container.AbstractNamedContainerProvider;
import io.github.dimkich.integration.testing.container.lifecycle.ContainerLauncher;
import io.github.dimkich.integration.testing.kafka.config.KafkaConnectionBaseProperties;
import io.github.dimkich.integration.testing.kafka.config.KafkaProperties;
import org.springframework.util.StringUtils;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Kafka adapter of the named container bootstrap.
 * <p>
 * The core {@link AbstractNamedContainerProvider} creates and starts the container. This provider
 * applies the startup profile selected by the image, publishes the broker address and validates
 * external connections. The broker address is always {@code host:mapped-port}; the advertised
 * listener inside the container is configured by {@link KafkaBrokerContainer}.
 */
class KafkaContainerProvider extends AbstractNamedContainerProvider<KafkaConnectionBaseProperties,
        KafkaContainerProperties> {

    KafkaContainerProvider() {
        super("Kafka", KafkaProperties.CONNECTIONS_PREFIX, KafkaConnectionBaseProperties.class,
                KafkaConnectionBaseProperties::new);
    }

    @Override
    public boolean isContainerized(KafkaConnectionBaseProperties connection) {
        return connection.isContainerized();
    }

    @Override
    public Set<String> getSpecificationProperties() {
        return Set.of("container", "bootstrap-servers");
    }

    @Override
    protected KafkaContainerProperties getContainerProperties(KafkaConnectionBaseProperties connection) {
        return connection.getContainer() == null ? new KafkaContainerProperties() : connection.getContainer();
    }

    @Override
    protected GenericContainer<?> createContainer(KafkaContainerProperties properties) {
        return new KafkaBrokerContainer(ContainerLauncher.getDockerImageName(properties), properties);
    }

    @Override
    protected void configureContainer(GenericContainer<?> container, KafkaConnectionBaseProperties connection,
                                      KafkaContainerProperties properties) {
        container.withExposedPorts(properties.resolvePort());
        properties.resolveEnvironment().forEach(container::withEnv);
        List<String> command = properties.resolveCommand();
        if (!command.isEmpty()) {
            container.withCommand(command.toArray(String[]::new));
        }
        String logMessage = properties.resolveWaitLogMessage();
        if (StringUtils.hasText(logMessage)) {
            container.waitingFor(Wait.forLogMessage(logMessage, properties.resolveWaitLogTimes()));
        }
    }

    @Override
    protected Map<String, Object> endpointProperties(String name, KafkaConnectionBaseProperties connection,
                                                     GenericContainer<?> container) {
        int port = getContainerProperties(connection).resolvePort();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("bootstrap-servers", container.getHost() + ":" + container.getMappedPort(port));
        return values;
    }

    @Override
    public void initializeExternal(String name, KafkaConnectionBaseProperties connection) {
        connection.validateExternal(name);
    }
}
