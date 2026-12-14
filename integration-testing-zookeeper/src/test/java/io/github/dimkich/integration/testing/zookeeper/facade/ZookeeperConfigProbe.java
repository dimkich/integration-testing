package io.github.dimkich.integration.testing.zookeeper.facade;

import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperBatchSettings;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperConnectionSettings;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperBatchProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperBeanDefinitionsPostProcessor;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionBaseProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperPathProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperRootResolver;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperShutdownListener;
import io.github.dimkich.integration.testing.zookeeper.config.container.ZookeeperContainerProperties;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperChangeTracker;
import io.github.sugarcubes.cloner.Cloner;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.apache.zookeeper.ZooKeeper;
import org.mockito.Mockito;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.mock.env.MockEnvironment;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Test probe of the configuration normalization and validation.
 * <p>
 * An XML case cannot expect an exception from the regular context startup, so the probe builds
 * isolated configuration objects and returns the simple name of the failure. Nothing is bound to
 * the running application context.
 */
public class ZookeeperConfigProbe {

    private final Cloner identityCloner = new Cloner() {
        @Override
        public <T> T clone(T object) {
            return object;
        }
    };

    private final PropertyInheritanceMerger merger = new PropertyInheritanceMerger(identityCloner);
    private final ZookeeperRootResolver rootResolver;

    /**
     * Creates a probe.
     *
     * @param rootResolver managed root normalizer
     */
    public ZookeeperConfigProbe(ZookeeperRootResolver rootResolver) {
        this.rootResolver = rootResolver;
    }

    /**
     * Prepares a connection with null collections and a nullable default schema.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String prepareDefaults() {
        ZookeeperConnectionProperties properties = new ZookeeperConnectionProperties();
        properties.setDefaultSchema(new ZookeeperPathProperties());
        properties.getDefaultSchema().setExcludedFields(null);
        properties.setSchemas(null);
        properties.setExcludedFields(null);
        ZookeeperProperties global = new ZookeeperProperties();
        global.setBatch(new ZookeeperBatchProperties());
        global.getBatch().setReadLevelPaths(7);
        global.getBatch().setReadPaths(8);
        try {
            properties.prepare("probe", global, merger, rootResolver);
            boolean inherited = properties.resolveBatchSettings().readLevelBatchPaths() == 7
                    && properties.resolveBatchSettings().readBatchPaths() == 8;

            ZookeeperConnectionProperties overridden = new ZookeeperConnectionProperties();
            overridden.setDefaultSchema(new ZookeeperPathProperties());
            overridden.setBatch(new ZookeeperBatchProperties());
            overridden.getBatch().setReadLevelPaths(9);
            overridden.prepare("probe", global, merger, rootResolver);
            boolean overrides = overridden.resolveBatchSettings().readLevelBatchPaths() == 9
                    && overridden.resolveBatchSettings().readBatchPaths() == 8;
            return properties.getSchemas().isEmpty() && properties.getExcludedFields().isEmpty()
                    && properties.getDefaultSchema().getExcludedFields().isEmpty()
                    && inherited && overrides ? "ok" : "unexpected";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Resolves the container port with default, zero, negative and custom values.
     *
     * @return resolved ports
     */
    public String containerPortEdges() {
        ZookeeperContainerProperties properties = new ZookeeperContainerProperties();
        int defaults = properties.resolvePort();
        properties.setPort(0);
        int zero = properties.resolvePort();
        properties.setPort(-5);
        int negative = properties.resolvePort();
        properties.setPort(1234);
        int custom = properties.resolvePort();
        return "default=" + defaults + ",zero=" + zero + ",negative=" + negative
                + ",custom=" + custom;
    }

    /**
     * Resolves the container wait log count with default, zero, negative and custom values.
     *
     * @return resolved wait counts
     */
    public String containerWaitEdges() {
        ZookeeperContainerProperties properties = new ZookeeperContainerProperties();
        int defaults = properties.resolveWaitLogTimes();
        properties.setWaitLogTimes(0);
        int zero = properties.resolveWaitLogTimes();
        properties.setWaitLogTimes(-1);
        int negative = properties.resolveWaitLogTimes();
        properties.setWaitLogTimes(3);
        int custom = properties.resolveWaitLogTimes();
        return "default=" + defaults + ",zero=" + zero + ",negative=" + negative
                + ",custom=" + custom;
    }

    /**
     * Closes only already-created beans during shutdown.
     *
     * @return number of clients instantiated by the shutdown listener
     */
    public String shutdownDoesNotInstantiateClients() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        AtomicInteger created = new AtomicInteger();
        Supplier<ZookeeperClient> supplier = () -> {
            created.incrementAndGet();
            return (ZookeeperClient) Proxy.newProxyInstance(
                    ZookeeperClient.class.getClassLoader(),
                    new Class<?>[]{ZookeeperClient.class},
                    (proxy, method, args) -> {
                        if (method.getReturnType() == int.class) {
                            return 1000;
                        }
                        if (method.getReturnType() == boolean.class) {
                            return false;
                        }
                        return null;
                    });
        };
        factory.registerBeanDefinition("probeClient", BeanDefinitionBuilder
                .genericBeanDefinition(ZookeeperClient.class, supplier).getBeanDefinition());
        new ZookeeperShutdownListener(factory).beforeContainerStop();
        return "created=" + created.get();
    }

    /**
     * Checks that a raw application client is closed, but the listener does not wait for it.
     *
     * @return {@code closed} when the daemon close ran
     */
    public String shutdownClosesRawClient() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        ZooKeeper zooKeeper = Mockito.mock(ZooKeeper.class);
        CountDownLatch closed = new CountDownLatch(1);
        try {
            Mockito.doAnswer(invocation -> {
                closed.countDown();
                return null;
            }).when(zooKeeper).close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "InterruptedException";
        }
        factory.registerSingleton("probeRawClient", zooKeeper);
        new ZookeeperShutdownListener(factory).beforeContainerStop();
        try {
            return closed.await(2, TimeUnit.SECONDS) ? "closed" : "timeout";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "InterruptedException";
        }
    }

    /**
     * Prepares a connection with a blank path pattern.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String prepareBlankPattern() {
        ZookeeperConnectionProperties properties = new ZookeeperConnectionProperties();
        properties.setDefaultSchema(new ZookeeperPathProperties());
        properties.getSchemas().put("", new ZookeeperPathProperties());
        try {
            properties.prepare("probe", new ZookeeperProperties(), merger, rootResolver);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks that a global ignored schema survives a connection override that only sets serde.
     *
     * @return resolved ignore flag
     */
    public String inheritedIgnore() {
        ZookeeperProperties defaults = new ZookeeperProperties();
        defaults.setSchemas(new LinkedHashMap<>());
        ZookeeperPathProperties global = new ZookeeperPathProperties();
        global.setIgnore(true);
        defaults.getSchemas().put("/test/secure", global);

        ZookeeperConnectionProperties properties = new ZookeeperConnectionProperties();
        properties.setDefaultSchema(new ZookeeperPathProperties());
        properties.getSchemas().put("/test/secure", new ZookeeperPathProperties());
        try {
            properties.prepare("probe", defaults, merger, rootResolver);
            return "ignored=" + properties.getSchemas().get("/test/secure").resolveIgnore();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks that the global change-tracking flag is inherited by a connection.
     *
     * @return resolved flag
     */
    public String inheritedWatchChanges() {
        ZookeeperProperties defaults = new ZookeeperProperties();
        defaults.setWatchChanges(false);
        ZookeeperConnectionProperties properties = new ZookeeperConnectionProperties();
        properties.setDefaultSchema(new ZookeeperPathProperties());
        try {
            properties.prepare("probe", defaults, merger, rootResolver);
            return "watch=" + properties.resolveWatchChanges();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks that the global endpoint is visible to the pre-Spring container probe and that a
     * local endpoint still wins.
     *
     * @return resolved container flags and endpoint
     */
    public String endpointDefaults() {
        ZookeeperConnectionBaseProperties defaults = new ZookeeperConnectionBaseProperties();
        defaults.setConnectString("global:2181");
        defaults.setPort(1234);
        ZookeeperConnectionBaseProperties inherited = new ZookeeperConnectionBaseProperties();
        inherited.applyEndpointDefaults(defaults);
        ZookeeperConnectionBaseProperties localHost = new ZookeeperConnectionBaseProperties();
        localHost.setHost("local");
        localHost.applyEndpointDefaults(defaults);
        return "inheritedContainer=" + inherited.isContainerized()
                + ",inheritedConnect=" + inherited.resolveConnectString()
                + ",localContainer=" + localHost.isContainerized()
                + ",localConnect=" + localHost.resolveConnectString();
    }

    /**
     * Checks that the pre-Spring binder can read the global endpoint without failing on the
     * connection map.
     *
     * @return bound endpoint
     */
    public String bindGlobalEndpoint() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("integration.testing.zookeeper" + ".connect-string", "global:2181");
        environment.setProperty("integration.testing.zookeeper" + ".port", "1234");
        environment.setProperty("integration.testing.zookeeper" + ".batch.read-level-paths", "7");
        environment.setProperty("integration.testing.zookeeper" + ".batch.read-paths", "8");
        environment.setProperty("integration.testing.zookeeper" + ".batch.write-operations", "9");
        environment.setProperty("integration.testing.zookeeper" + ".batch.write-bytes", "1000");
        try {
            ZookeeperConnectionBaseProperties bound = Binder.get(environment)
                    .bind("integration.testing.zookeeper", ZookeeperConnectionBaseProperties.class)
                    .orElseGet(ZookeeperConnectionBaseProperties::new);
            return "connect=" + bound.resolveConnectString() + ",container="
                    + bound.isContainerized() + ",batch=" + describeBatch(bound);
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks that path patterns must be absolute and normalized.
     *
     * @return failure names for relative, trailing-slash and parent-segment patterns
     */
    public String invalidPatterns() {
        return "relative=" + preparePattern("test/a")
                + ",trailing=" + preparePattern("/test/a/")
                + ",parent=" + preparePattern("/test/../a");
    }

    private String preparePattern(String pattern) {
        ZookeeperConnectionProperties properties = new ZookeeperConnectionProperties();
        properties.setDefaultSchema(new ZookeeperPathProperties());
        properties.getSchemas().put(pattern, new ZookeeperPathProperties());
        try {
            properties.prepare("probe", new ZookeeperProperties(), merger, rootResolver);
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Prepares a connection whose path schema has a null excluded-fields set.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String prepareNullSchema() {
        ZookeeperConnectionProperties properties = new ZookeeperConnectionProperties();
        properties.setDefaultSchema(new ZookeeperPathProperties());
        ZookeeperPathProperties schema = new ZookeeperPathProperties();
        schema.setExcludedFields(null);
        properties.getSchemas().put("/test/probe", schema);
        try {
            properties.prepare("probe", new ZookeeperProperties(), merger, rootResolver);
            return properties.getSchemas().get("/test/probe").getExcludedFields().isEmpty()
                    ? "ok" : "unexpected";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Resolves a connect string of an empty connection.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String missingConnectString() {
        try {
            return new ZookeeperConnectionBaseProperties().resolveConnectString();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Validates an external connection without an endpoint.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String missingEndpoint() {
        try {
            new ZookeeperConnectionBaseProperties().validateExternal("probe");
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Returns the session timeout of an empty connection, so the default is checked.
     *
     * @return resolved session timeout
     */
    public String defaultSessionTimeout() {
        return String.valueOf(new ZookeeperConnectionBaseProperties().resolveSessionTimeoutMs());
    }

    /**
     * Requests a connection that is not configured.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String unknownConnection() {
        try {
            new ZookeeperProperties().getConnection("absent");
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Initializes global properties whose sections are null.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String initWithoutSections() {
        ZookeeperProperties properties = new ZookeeperProperties();
        properties.setMerger(merger);
        properties.setDefaultSchema(null);
        properties.setSchemas(null);
        properties.setExcludedFields(null);
        properties.setConnections(null);
        try {
            properties.init();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Initializes global properties with a null connection entry.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String initWithNullConnection() {
        ZookeeperProperties properties = new ZookeeperProperties();
        properties.setMerger(merger);
        Map<String, ZookeeperConnectionProperties> connections = new LinkedHashMap<>();
        connections.put("probe", null);
        properties.setConnections(connections);
        try {
            properties.init();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Resolves container settings of a connection without a container block.
     *
     * @return resolved container class or the simple name of the failure
     */
    public String defaultContainer() {
        try {
            return new ZookeeperConnectionBaseProperties().resolveContainer()
                    .getClass().getSimpleName();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Returns the resolved connection defaults and container flags of an empty connection.
     *
     * @return resolved values and flags
     */
    public String connectionDefaults() {
        ZookeeperConnectionBaseProperties defaults = new ZookeeperConnectionBaseProperties();
        ZookeeperConnectionBaseProperties zero = new ZookeeperConnectionBaseProperties();
        zero.setPort(0);
        zero.setSessionTimeoutMs(0);
        zero.setConnectionTimeoutMs(0);
        zero.setBatch(null);
        ZookeeperConnectionBaseProperties custom = new ZookeeperConnectionBaseProperties();
        custom.setPort(1234);
        custom.setSessionTimeoutMs(12345);
        custom.setConnectionTimeoutMs(23456);
        custom.setBatch(new ZookeeperBatchProperties());
        custom.getBatch().setReadLevelPaths(7);
        custom.getBatch().setReadPaths(8);
        custom.getBatch().setWriteOperations(9);
        custom.getBatch().setWriteBytes(1000);

        ZookeeperConnectionBaseProperties external = new ZookeeperConnectionBaseProperties();
        external.setConnectString("127.0.0.1:2181");
        ZookeeperConnectionBaseProperties host = new ZookeeperConnectionBaseProperties();
        host.setHost("127.0.0.1");
        ZookeeperConnectionBaseProperties disabled = new ZookeeperConnectionBaseProperties();
        ZookeeperContainerProperties container = new ZookeeperContainerProperties();
        container.setEnabled(false);
        disabled.setContainer(container);

        ZookeeperConnectionSettings settings = new ZookeeperConnectionSettings(
                "127.0.0.1:2181", 1000, 2000, "digest", null);
        ZookeeperConnectionSettings nullBatch = new ZookeeperConnectionSettings(
                "127.0.0.1:2181", 1000, 2000, "digest", null, null);
        boolean settingsDefault = settings.batch().equals(new ZookeeperBatchSettings())
                && nullBatch.batch().equals(new ZookeeperBatchSettings());

        return "port=" + defaults.resolvePort() + ",portZero=" + zero.resolvePort()
                + ",portCustom=" + custom.resolvePort()
                + ",session=" + defaults.resolveSessionTimeoutMs()
                + ",sessionZero=" + zero.resolveSessionTimeoutMs()
                + ",sessionCustom=" + custom.resolveSessionTimeoutMs()
                + ",connection=" + defaults.resolveConnectionTimeoutMs()
                + ",connectionZero=" + zero.resolveConnectionTimeoutMs()
                + ",connectionCustom=" + custom.resolveConnectionTimeoutMs()
                + ",container=" + defaults.isContainerized()
                + ",containerExternal=" + external.isContainerized()
                + ",containerHost=" + host.isContainerized()
                + ",containerDisabled=" + disabled.isContainerized()
                + ",batch=" + describeBatch(defaults)
                + ",batchZero=" + describeBatch(zero)
                + ",batchCustom=" + describeBatch(custom)
                + ",settingsDefault=" + settingsDefault;
    }

    private String describeBatch(ZookeeperConnectionBaseProperties properties) {
        ZookeeperBatchSettings batch = properties.resolveBatchSettings();
        return batch.readLevelBatchPaths() + "/" + batch.readBatchPaths() + "/"
                + batch.writeBatchOperations() + "/" + batch.writeBatchBytes();
    }

    /**
     * Returns the container readiness defaults and their configured overrides.
     *
     * @return resolved container values
     */
    public String containerDefaults() {
        ZookeeperContainerProperties defaults = new ZookeeperContainerProperties();
        ZookeeperContainerProperties custom = new ZookeeperContainerProperties();
        custom.setPort(1234);
        custom.setWaitLogMessage("ready");
        custom.setWaitLogTimes(2);
        ZookeeperConnectionBaseProperties connection = new ZookeeperConnectionBaseProperties();
        connection.setContainer(custom);
        return "port=" + defaults.resolvePort() + ",portCustom=" + custom.resolvePort()
                + ",waitDefault=" + new ZookeeperContainerProperties().resolveWaitLogMessage()
                        .equals(defaults.resolveWaitLogMessage())
                + ",waitCustom=" + "ready".equals(custom.resolveWaitLogMessage())
                + ",times=" + defaults.resolveWaitLogTimes()
                + ",timesCustom=" + custom.resolveWaitLogTimes()
                + ",resolved=" + (connection.resolveContainer() == custom);
    }

    /**
     * Checks the deleted-subtree collapse setting in its default, disabled and enabled states.
     *
     * @return resolved flags
     */
    public String collapseDeletedSubtrees() {
        ZookeeperConnectionProperties properties = new ZookeeperConnectionProperties();
        String defaultValue = String.valueOf(properties.isCollapseDeletedSubtrees());
        properties.setCollapseDeletedSubtrees(false);
        String disabled = String.valueOf(properties.isCollapseDeletedSubtrees());
        properties.setCollapseDeletedSubtrees(true);
        return "default=" + defaultValue + ",false=" + disabled
                + ",true=" + properties.isCollapseDeletedSubtrees();
    }

    /**
     * Prepares a connection whose path pattern maps to a null schema.
     *
     * @return {@code ok} when the null schema is replaced by defaults
     */
    public String prepareNullSchemaValue() {
        ZookeeperConnectionProperties properties = new ZookeeperConnectionProperties();
        properties.setDefaultSchema(new ZookeeperPathProperties());
        properties.getSchemas().put("/test/probe", null);
        try {
            properties.prepare("probe", new ZookeeperProperties(), merger, rootResolver);
            return properties.getSchemas().get("/test/probe").getExcludedFields().isEmpty()
                    ? "ok" : "unexpected";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Runs the bean-definition post-processor over an environment without connections.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String postProcessorWithoutConnections() {
        ZookeeperBeanDefinitionsPostProcessor postProcessor = new ZookeeperBeanDefinitionsPostProcessor();
        postProcessor.setEnvironment(new MockEnvironment());
        try {
            postProcessor.postProcessBeanDefinitionRegistry(new DefaultListableBeanFactory());
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Runs the bean-definition post-processor without an environment.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String postProcessorWithoutEnvironment() {
        ZookeeperBeanDefinitionsPostProcessor postProcessor = new ZookeeperBeanDefinitionsPostProcessor();
        try {
            postProcessor.postProcessBeanDefinitionRegistry(new DefaultListableBeanFactory());
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Runs the bean-definition post-processor without a registered properties bean.
     *
     * @return {@code ok} or the simple name of the failure
     */
    public String postProcessorWithoutPropertiesBean() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("integration.testing.zookeeper.connections" + ".probe.root-path", "/test");
        ZookeeperBeanDefinitionsPostProcessor postProcessor = new ZookeeperBeanDefinitionsPostProcessor();
        postProcessor.setEnvironment(environment);
        try {
            postProcessor.postProcessBeanDefinitionRegistry(new DefaultListableBeanFactory());
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Initializes global properties whose sections are already present.
     *
     * @return whether the existing sections are kept
     */
    public String initWithSections() {
        ZookeeperProperties properties = new ZookeeperProperties();
        properties.setMerger(merger);
        ZookeeperPathProperties schema = new ZookeeperPathProperties();
        Map<String, ZookeeperPathProperties> schemas = new LinkedHashMap<>();
        schemas.put("/test", schema);
        Set<String> excluded = new LinkedHashSet<>();
        excluded.add("body");
        Map<String, ZookeeperConnectionProperties> connections = new LinkedHashMap<>();
        properties.setDefaultSchema(schema);
        properties.setSchemas(schemas);
        properties.setExcludedFields(excluded);
        properties.setConnections(connections);
        properties.init();
        return "default=" + (properties.getDefaultSchema() == schema)
                + ",schemas=" + (properties.getSchemas() == schemas)
                + ",excluded=" + (properties.getExcludedFields() == excluded)
                + ",connections=" + properties.getConnections().isEmpty();
    }

    /**
     * Checks that explicitly configured serde sources survive the default-source step.
     *
     * @return resolved type, reference and materialized excluded fields
     */
    public String pathDefaultSource() {
        ZookeeperPathProperties explicitType = new ZookeeperPathProperties();
        explicitType.setType("json");
        explicitType.setExcludedFields(null);
        explicitType.applyDefaultSource();
        ZookeeperPathProperties explicitRef = new ZookeeperPathProperties();
        explicitRef.setBeanRef("probeSerde");
        explicitRef.applyDefaultSource();
        return "type=" + explicitType.getType()
                + ",refType=" + (explicitRef.getType() == null ? "unset" : explicitRef.getType())
                + ",excluded=" + explicitType.getExcludedFields().isEmpty();
    }

    /**
     * Checks connection-level flags and endpoint validation.
     *
     * @return resolved watch flags and endpoint outcomes
     */
    public String connectionEdges() {
        ZookeeperConnectionBaseProperties unset = new ZookeeperConnectionBaseProperties();
        ZookeeperConnectionBaseProperties enabled = new ZookeeperConnectionBaseProperties();
        enabled.setWatchChanges(true);
        ZookeeperConnectionBaseProperties disabled = new ZookeeperConnectionBaseProperties();
        disabled.setWatchChanges(false);
        ZookeeperConnectionBaseProperties connect = new ZookeeperConnectionBaseProperties();
        connect.setConnectString("probe:2181");
        ZookeeperConnectionBaseProperties host = new ZookeeperConnectionBaseProperties();
        host.setHost("probe");
        try {
            unset.applyEndpointDefaults(null);
            return "watchDefault=" + unset.resolveWatchChanges()
                    + ",watchOn=" + enabled.resolveWatchChanges()
                    + ",watchOff=" + disabled.resolveWatchChanges()
                    + ",endpointNull=ok"
                    + ",connect=" + validateExternal(connect)
                    + ",host=" + validateExternal(host)
                    + ",empty=" + validateExternal(new ZookeeperConnectionBaseProperties());
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Runs the bean-definition post-processor twice on the same registry.
     *
     * @return whether the connection beans are registered exactly once
     */
    public String postProcessorTwice() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerSingleton("zookeeperProperties", new ZookeeperProperties());
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("integration.testing.zookeeper.connections.probe.root-path", "/test");
        ZookeeperBeanDefinitionsPostProcessor postProcessor = new ZookeeperBeanDefinitionsPostProcessor();
        postProcessor.setEnvironment(environment);
        try {
            postProcessor.postProcessBeanDefinitionRegistry(factory);
            postProcessor.postProcessBeanDefinitionRegistry(factory);
            return "client=" + factory.containsBeanDefinition("probeZookeeperClient")
                    + ",storage=" + factory.containsBeanDefinition("probeTestDataStorage");
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks that shutdown swallows failures of the change tracker and the client.
     *
     * @return {@code ok} when both failures are ignored
     */
    public String shutdownFailures() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        ZookeeperChangeTracker tracker = Mockito.mock(ZookeeperChangeTracker.class);
        Mockito.doThrow(new RuntimeException("tracker failure")).when(tracker).close();
        factory.registerSingleton("probeTrackerFailure", tracker);
        ZookeeperClient client = Mockito.mock(ZookeeperClient.class);
        Mockito.when(client.getName()).thenReturn("probe");
        Mockito.doThrow(new RuntimeException("client failure")).when(client).close();
        factory.registerSingleton("probeClientFailure", client);
        try {
            new ZookeeperShutdownListener(factory).beforeContainerStop();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks shutdown with a bean factory that is not a configurable bean factory and with a
     * failing bean lookup.
     *
     * @return close and lookup outcomes
     */
    public String shutdownPlainFactory() {
        ListableBeanFactory factory = Mockito.mock(ListableBeanFactory.class);
        ZookeeperClient client = Mockito.mock(ZookeeperClient.class);
        Mockito.when(client.getName()).thenReturn("probe");
        Mockito.when(factory.getBeansOfType(ZookeeperClient.class, false, false))
                .thenReturn(Map.of("probe", client));
        Mockito.when(factory.getBeansOfType(ZookeeperChangeTracker.class, false, false))
                .thenReturn(Map.of());
        Mockito.when(factory.getBeansOfType(ZooKeeper.class, false, false)).thenReturn(Map.of());
        new ZookeeperShutdownListener(factory).beforeContainerStop();
        Mockito.verify(client).close();

        ListableBeanFactory failing = Mockito.mock(ListableBeanFactory.class);
        Mockito.when(failing.getBeansOfType(Mockito.any(), Mockito.eq(false),
                Mockito.eq(false))).thenThrow(new RuntimeException("lookup failure"));
        try {
            new ZookeeperShutdownListener(failing).beforeContainerStop();
            return "closed=ok,lookup=ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks that a failing individual bean lookup does not break shutdown.
     *
     * @return {@code ok} when the failure is ignored
     */
    public String shutdownFailingBean() {
        ConfigurableListableBeanFactory factory = Mockito.mock(ConfigurableListableBeanFactory.class);
        Mockito.when(factory.getBeanNamesForType(ZookeeperChangeTracker.class, false, false))
                .thenReturn(new String[]{"badTracker"});
        Mockito.when(factory.containsSingleton("badTracker")).thenReturn(true);
        Mockito.when(factory.getBean("badTracker", ZookeeperChangeTracker.class))
                .thenThrow(new RuntimeException("bean failure"));
        Mockito.when(factory.getBeanNamesForType(ZookeeperClient.class, false, false))
                .thenReturn(new String[0]);
        Mockito.when(factory.getBeanNamesForType(ZooKeeper.class, false, false))
                .thenReturn(new String[0]);
        try {
            new ZookeeperShutdownListener(factory).beforeContainerStop();
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks which application events trigger the shutdown listener.
     *
     * @return supported event flags
     */
    public String shutdownEvents() {
        ZookeeperShutdownListener listener =
                new ZookeeperShutdownListener(new DefaultListableBeanFactory());
        return "contextClosed=" + listener.supportsEventType(ContextClosedEvent.class)
                + ",applicationFailed=" + listener.supportsEventType(ApplicationFailedEvent.class)
                + ",refreshed=" + listener.supportsEventType(ContextRefreshedEvent.class);
    }

    /**
     * Checks that raw clients are closed in the background even when the close fails or is
     * interrupted.
     *
     * @return whether both background close attempts ran
     */
    public String shutdownRawClientFailures() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        CountDownLatch interruptedDone = new CountDownLatch(1);
        ZooKeeper interrupted = Mockito.mock(ZooKeeper.class);
        CountDownLatch failedDone = new CountDownLatch(1);
        ZooKeeper failed = Mockito.mock(ZooKeeper.class);
        try {
            Mockito.doAnswer(invocation -> {
                interruptedDone.countDown();
                throw new InterruptedException("interrupted close");
            }).when(interrupted).close();
            Mockito.doAnswer(invocation -> {
                failedDone.countDown();
                throw new RuntimeException("failed close");
            }).when(failed).close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "InterruptedException";
        }
        factory.registerSingleton("rawInterrupted", interrupted);
        factory.registerSingleton("rawFailed", failed);
        new ZookeeperShutdownListener(factory).beforeContainerStop();
        try {
            return "interrupted=" + interruptedDone.await(2, TimeUnit.SECONDS)
                    + ",failed=" + failedDone.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "InterruptedException";
        }
    }

    private String validateExternal(ZookeeperConnectionBaseProperties properties) {
        try {
            properties.validateExternal("probe");
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }
}
