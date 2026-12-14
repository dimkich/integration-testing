package io.github.dimkich.integration.testing.zookeeper.config.container;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.container.AbstractNamedContainerProvider;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionBaseProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * ZooKeeper adapter of the named container bootstrap.
 * <p>
 * The core {@link AbstractNamedContainerProvider} creates and starts the container. This provider
 * applies the ZooKeeper startup settings, publishes the endpoint and keeps an external endpoint
 * untouched.
 */
class ZookeeperContainerProvider extends AbstractNamedContainerProvider<ZookeeperConnectionBaseProperties,
        ZookeeperContainerProperties> {

    ZookeeperContainerProvider() {
        super("ZooKeeper", "integration.testing.zookeeper.connections",
                ZookeeperConnectionBaseProperties.class, ZookeeperConnectionBaseProperties::new);
    }

    @Override
    public boolean isContainerized(ZookeeperConnectionBaseProperties connection) {
        return connection.isContainerized();
    }

    @Override
    public Set<String> getSpecificationProperties() {
        return Set.of("container", "connect-string", "host", "port");
    }

    /**
     * Binds only the requested connection: another connection may reference an endpoint published
     * by a container started later, and binding the whole map would fail on that entry.
     */
    @Override
    public ZookeeperConnectionBaseProperties bindConnection(ConfigurableEnvironment environment, String name) {
        ZookeeperConnectionBaseProperties connection;
        if (ConnectionNames.hasDescendants(environment, getPrefix(), name)) {
            connection = Binder.get(environment)
                    .bind(getPrefix() + "." + ConnectionNames.canonical(name), getConnectionType())
                    .orElseGet(getConnectionFactory());
        } else {
            connection = getConnectionFactory().get();
        }
        // The container decision is made before the Spring context applies global defaults.
        // Without this step an empty or endpoint-less connection starts a container even when a
        // global external endpoint is configured.
        ZookeeperConnectionBaseProperties defaults = Binder.get(environment)
                .bind("integration.testing.zookeeper", getConnectionType())
                .orElseGet(getConnectionFactory());
        connection.applyEndpointDefaults(defaults);
        return connection;
    }

    @Override
    protected ZookeeperContainerProperties getContainerProperties(ZookeeperConnectionBaseProperties connection) {
        return connection.resolveContainer();
    }

    @Override
    protected void configureContainer(GenericContainer<?> container, ZookeeperConnectionBaseProperties connection,
                                      ZookeeperContainerProperties properties) {
        int port = properties.resolvePort();
        container.withExposedPorts(port);
        container.withEnv("ZOO_STANDALONE_ENABLED", "true");
        container.withEnv("ZOO_ADMINSERVER_ENABLED", "false");
        container.withEnv("ZOO_4LW_COMMANDS_WHITELIST", "ruok,stat");
        container.withEnv("ZOO_CFG_EXTRA", configExtra(port, properties));
        container.waitingFor(Wait.forLogMessage(properties.resolveWaitLogMessage(),
                properties.resolveWaitLogTimes()));
    }

    @Override
    protected Map<String, Object> endpointProperties(String name, ZookeeperConnectionBaseProperties connection,
                                                     GenericContainer<?> container) {
        int port = getContainerProperties(connection).resolvePort();
        int mappedPort = container.getMappedPort(port);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("host", container.getHost());
        values.put("port", mappedPort);
        values.put("connect-string", container.getHost() + ":" + mappedPort);
        values.put("container.enabled", true);
        return values;
    }

    private String configExtra(int port, ZookeeperContainerProperties properties) {
        String extra = "zookeeper.extendedTypesEnabled=true";
        if (!properties.isDefaultPort()) {
            extra += " clientPort=" + port;
        }
        return extra;
    }
}
