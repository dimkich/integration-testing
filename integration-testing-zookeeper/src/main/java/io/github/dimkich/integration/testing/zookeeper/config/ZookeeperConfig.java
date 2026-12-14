package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNode;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReservedPaths;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperNodePresenter;
import org.apache.zookeeper.KeeperException;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * Spring configuration for ZooKeeper integration testing.
 * <p>
 * Imported by {@link io.github.dimkich.integration.testing.zookeeper.EnableTestZookeeper}.
 * Connections are declared under {@code integration.testing.zookeeper.connections}; the framework
 * opens its own session for every connection instead of borrowing a Curator or ZooKeeper client
 * from the application. The post-processor discovers connection names and delegates the component
 * graph of each connection to {@link ZookeeperConnectionBeanDefinitions}.
 */
@Configuration
@EnableConfigurationProperties(ZookeeperProperties.class)
@Import(ZookeeperBeanDefinitionsPostProcessor.class)
public class ZookeeperConfig {

    /**
     * Registers the znode model type and its diff presentation.
     * <p>
     * A ZooKeeper error may be asserted as a method result or a stub result in expected test data.
     * The type registry knows only registered classes, so the library exceptions used in expected
     * data are registered explicitly; otherwise their type names are written in a form that cannot
     * be read back.
     *
     * @return test setup module
     */
    @Bean
    TestSetupModule zookeeperTestSetupModule() {
        return new TestSetupModule()
                .addSubTypes(ZookeeperNode.class)
                .addSubTypes(KeeperException.NoChildrenForEphemeralsException.class,
                        KeeperException.ConnectionLossException.class,
                        KeeperException.SessionExpiredException.class,
                        KeeperException.SessionMovedException.class,
                        KeeperException.OperationTimeoutException.class,
                        KeeperException.RequestTimeoutException.class,
                        KeeperException.NodeExistsException.class,
                        KeeperException.NoNodeException.class,
                        KeeperException.NotEmptyException.class)
                .addDiffPresenter(ZookeeperNode.class, new ZookeeperNodePresenter());
    }

    /**
     * Makes the binder descend into the endpoint properties published by the probe.
     *
     * @return configuration properties bind handler advisor
     */
    @Bean
    ZookeeperConnectionBindHandlerAdvisor zookeeperConnectionBindHandlerAdvisor() {
        return new ZookeeperConnectionBindHandlerAdvisor();
    }

    /**
     * Declares the subtrees that the framework never manages.
     *
     * @return reserved path policy
     */
    @Bean
    ZookeeperReservedPaths zookeeperReservedPaths() {
        return new ZookeeperReservedPaths(
                new ZookeeperPath("/zookeeper"),
                new ZookeeperPath("/.integration-testing-zookeeper"));
    }

    /**
     * Declares the managed root normalizer.
     *
     * @param reservedPaths reserved path policy
     * @return root resolver
     */
    @Bean
    ZookeeperRootResolver zookeeperRootResolver(ZookeeperReservedPaths reservedPaths) {
        return new ZookeeperRootResolver(reservedPaths);
    }

    /**
     * Closes framework and application ZooKeeper clients before the container probe stops their
     * container.
     *
     * @param beanFactory bean factory of this context
     * @return shutdown listener
     */
    @Bean
    ZookeeperShutdownListener zookeeperShutdownListener(ListableBeanFactory beanFactory) {
        return new ZookeeperShutdownListener(beanFactory);
    }
}
