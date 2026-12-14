package io.github.dimkich.integration.testing.zookeeper.config.container;

import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionBaseProperties;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.containers.GenericContainer;

/**
 * Test probe of the pre-Spring container decision.
 * <p>
 * The probe binds a connection without its own block, so the global endpoint must be inherited
 * before the container is started. It also checks the extra configuration of a non-default port.
 */
public class ZookeeperContainerProbe {

    /**
     * Binds a connection that has no connection-specific properties.
     *
     * @return inherited connect string and container flag
     */
    public String bindWithoutConnectionBlock() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("integration.testing.zookeeper.connect-string", "global:2181");
        environment.setProperty("integration.testing.zookeeper.port", "1234");
        ZookeeperConnectionBaseProperties connection =
                new ZookeeperContainerProvider().bindConnection(environment, "absent");
        return "connect=" + connection.resolveConnectString()
                + ",container=" + connection.isContainerized();
    }

    /**
     * Configures a container with a non-default client port.
     *
     * @return the generated extra configuration
     */
    public String customPortConfiguration() {
        ZookeeperContainerProperties properties = new ZookeeperContainerProperties();
        properties.setPort(1234);
        GenericContainer<?> container = new GenericContainer<>("zookeeper:3.6");
        try {
            new ZookeeperContainerProvider().configureContainer(container,
                    new ZookeeperConnectionBaseProperties(), properties);
            return "extra=" + container.getEnvMap().get("ZOO_CFG_EXTRA");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }
}
