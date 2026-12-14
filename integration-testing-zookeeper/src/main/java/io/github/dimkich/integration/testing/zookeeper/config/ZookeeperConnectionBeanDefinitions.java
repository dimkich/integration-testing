package io.github.dimkich.integration.testing.zookeeper.config;

import io.github.dimkich.integration.testing.zookeeper.ZookeeperWaitCompletion;
import io.github.dimkich.integration.testing.zookeeper.client.DefaultZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperBatchSettings;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperConnectionSettings;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRoot;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperScope;
import io.github.dimkich.integration.testing.zookeeper.registry.ZookeeperPathSchemaRegistry;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperChangeTracker;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperSeeder;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperTestDataStorage;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperTreeReader;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.RuntimeBeanReference;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;

/**
 * Spring bean definitions of one configured ZooKeeper connection.
 * <p>
 * The class owns the derived bean names and the component graph of a connection. The
 * configuration post-processor only discovers connection names and delegates registration here,
 * so the connection graph can change without touching the environment scan.
 */
final class ZookeeperConnectionBeanDefinitions {

    private final String name;
    private final String properties;
    private final String connectionProperties;
    private final String connectionSettings;
    private final String batchSettings;
    private final String root;
    private final String scope;
    private final String client;
    private final String pathSchemaRegistry;
    private final String treeReader;
    private final String seeder;
    private final String changeTracker;
    private final String waitCompletion;
    private final String storage;

    /**
     * Creates definitions for one connection.
     *
     * @param name       connection name
     * @param properties bean name of the shared ZooKeeper properties
     */
    ZookeeperConnectionBeanDefinitions(String name, String properties) {
        this.name = name;
        this.properties = properties;
        this.connectionProperties = name + "ZookeeperConnectionProperties";
        this.connectionSettings = name + "ZookeeperConnectionSettings";
        this.batchSettings = name + "ZookeeperBatchSettings";
        this.root = name + "ZookeeperRoot";
        this.scope = name + "ZookeeperScope";
        this.client = name + "ZookeeperClient";
        this.pathSchemaRegistry = name + "PathSchemaRegistry";
        this.treeReader = name + "TreeReader";
        this.seeder = name + "Seeder";
        this.changeTracker = name + "ZookeeperChangeTracker";
        this.waitCompletion = name + "ZookeeperWaitCompletion";
        this.storage = name + "TestDataStorage";
    }

    /**
     * Registers the whole component graph of the connection.
     *
     * @param registry bean definition registry
     */
    void registerAll(BeanDefinitionRegistry registry) {
        register(registry, connectionProperties, createConnectionPropertiesDef());
        register(registry, connectionSettings, createConnectionSettingsDef());
        register(registry, batchSettings, createBatchSettingsDef());
        register(registry, root, createRootDef());
        register(registry, scope, createScopeDef());
        register(registry, client, createClientDef());
        register(registry, pathSchemaRegistry, createPathSchemaRegistryDef());
        register(registry, treeReader, createTreeReaderDef());
        register(registry, seeder, createSeederDef());
        register(registry, changeTracker, createChangeTrackerDef());
        register(registry, waitCompletion, createWaitCompletionDef());
        register(registry, storage, createStorageDef());
    }

    private BeanDefinition createConnectionPropertiesDef() {
        return BeanDefinitionBuilder.rootBeanDefinition(ZookeeperConnectionProperties.class)
                .setFactoryMethodOnBean("getConnection", properties)
                .addConstructorArgValue(name)
                .getBeanDefinition();
    }

    private BeanDefinition createConnectionSettingsDef() {
        return BeanDefinitionBuilder.rootBeanDefinition(ZookeeperConnectionSettings.class)
                .setFactoryMethodOnBean("resolveClientSettings", connectionProperties)
                .getBeanDefinition();
    }

    private BeanDefinition createBatchSettingsDef() {
        return BeanDefinitionBuilder.rootBeanDefinition(ZookeeperBatchSettings.class)
                .setFactoryMethodOnBean("resolveBatchSettings", connectionProperties)
                .getBeanDefinition();
    }

    private BeanDefinition createRootDef() {
        return BeanDefinitionBuilder.rootBeanDefinition(ZookeeperRoot.class)
                .setFactoryMethodOnBean("resolveRoot", connectionProperties)
                .getBeanDefinition();
    }

    private BeanDefinition createScopeDef() {
        return BeanDefinitionBuilder.genericBeanDefinition(ZookeeperScope.class)
                .addConstructorArgReference(root)
                .addConstructorArgReference(pathSchemaRegistry)
                .getBeanDefinition();
    }

    private BeanDefinition createClientDef() {
        AbstractBeanDefinition definition = BeanDefinitionBuilder
                .genericBeanDefinition(DefaultZookeeperClient.class)
                .addConstructorArgValue(name)
                .addConstructorArgReference(connectionSettings)
                .getBeanDefinition();
        definition.setDestroyMethodName("close");
        return definition;
    }

    private BeanDefinition createPathSchemaRegistryDef() {
        AbstractBeanDefinition definition = BeanDefinitionBuilder
                .genericBeanDefinition(ZookeeperPathSchemaRegistry.class)
                .addConstructorArgReference(connectionProperties)
                .getBeanDefinition();
        definition.setAutowireMode(AbstractBeanDefinition.AUTOWIRE_CONSTRUCTOR);
        return definition;
    }

    private BeanDefinition createTreeReaderDef() {
        return BeanDefinitionBuilder.genericBeanDefinition(ZookeeperTreeReader.class)
                .addConstructorArgReference(client)
                .addConstructorArgReference(pathSchemaRegistry)
                .addConstructorArgReference(scope)
                .addConstructorArgReference(batchSettings)
                .getBeanDefinition();
    }

    private BeanDefinition createSeederDef() {
        return BeanDefinitionBuilder.genericBeanDefinition(ZookeeperSeeder.class)
                .addConstructorArgReference(client)
                .addConstructorArgReference(treeReader)
                .addConstructorArgReference(pathSchemaRegistry)
                .addConstructorArgReference(scope)
                .getBeanDefinition();
    }

    private BeanDefinition createChangeTrackerDef() {
        return BeanDefinitionBuilder.genericBeanDefinition(ZookeeperChangeTracker.class)
                .addConstructorArgReference(client)
                .addConstructorArgReference(scope)
                .addConstructorArgReference(connectionProperties)
                .addConstructorArgReference("zookeeperReservedPaths")
                .getBeanDefinition();
    }

    private BeanDefinition createWaitCompletionDef() {
        return BeanDefinitionBuilder.genericBeanDefinition(ZookeeperWaitCompletion.class)
                .addConstructorArgReference(changeTracker)
                .getBeanDefinition();
    }

    private BeanDefinition createStorageDef() {
        AbstractBeanDefinition definition = BeanDefinitionBuilder
                .genericBeanDefinition(ZookeeperTestDataStorage.class)
                .getBeanDefinition();
        definition.setAutowireMode(AbstractBeanDefinition.AUTOWIRE_CONSTRUCTOR);
        definition.getConstructorArgumentValues().addIndexedArgumentValue(0, name);
        definition.getConstructorArgumentValues().addIndexedArgumentValue(1,
                new RuntimeBeanReference(seeder));
        definition.getConstructorArgumentValues().addIndexedArgumentValue(2,
                new RuntimeBeanReference(treeReader));
        definition.getConstructorArgumentValues().addIndexedArgumentValue(3,
                new RuntimeBeanReference(pathSchemaRegistry));
        definition.getConstructorArgumentValues().addIndexedArgumentValue(4,
                new RuntimeBeanReference(connectionProperties));
        definition.getConstructorArgumentValues().addIndexedArgumentValue(5,
                new RuntimeBeanReference(changeTracker));
        return definition;
    }

    private void register(BeanDefinitionRegistry registry, String beanName, BeanDefinition definition) {
        if (!registry.containsBeanDefinition(beanName)) {
            registry.registerBeanDefinition(beanName, definition);
        }
    }
}
