package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;

import java.util.Set;

/**
 * Registers the per-connection beans before the context refreshes.
 * <p>
 * The post-processor only discovers connection names; the component graph of each connection is
 * owned by {@link ZookeeperConnectionBeanDefinitions}.
 */
@Slf4j
@Setter
public class ZookeeperBeanDefinitionsPostProcessor
        implements BeanDefinitionRegistryPostProcessor, EnvironmentAware {

    private final String connectionsPrefix = "integration.testing.zookeeper.connections";

    private Environment environment;

    @Override
    public void postProcessBeanDefinitionRegistry(@NonNull BeanDefinitionRegistry registry)
            throws BeansException {
        Set<String> connectionNames = findConnectionNames();
        if (connectionNames.isEmpty()) {
            return;
        }
        String propertiesName = findPropertiesBeanName((ListableBeanFactory) registry);
        for (String connectionName : connectionNames) {
            ConnectionNames.validate("ZooKeeper", connectionName);
            new ZookeeperConnectionBeanDefinitions(connectionName, propertiesName)
                    .registerAll(registry);
            log.debug("Registered ZooKeeper beans for connection '{}'", connectionName);
        }
    }

    @Override
    public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory)
            throws BeansException {
    }

    private Set<String> findConnectionNames() {
        if (!(environment instanceof ConfigurableEnvironment configurable)) {
            throw new IllegalStateException(
                    "ZooKeeper bean registration requires a ConfigurableEnvironment");
        }
        return ConnectionNames.from(configurable, connectionsPrefix);
    }

    private String findPropertiesBeanName(ListableBeanFactory beanFactory) {
        String[] names = beanFactory.getBeanNamesForType(ZookeeperProperties.class, true, false);
        if (names.length == 0) {
            throw new IllegalStateException("Bean of type " + ZookeeperProperties.class.getName()
                    + " is not registered");
        }
        return names[0];
    }
}
