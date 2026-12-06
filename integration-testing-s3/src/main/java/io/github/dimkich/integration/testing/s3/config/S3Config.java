package io.github.dimkich.integration.testing.s3.config;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.initialization.TestInit;
import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3Properties;
import io.github.dimkich.integration.testing.s3.config.container.S3ContainerBootstrapConfig;
import io.github.dimkich.integration.testing.s3.initialization.S3StorageInit;
import io.github.dimkich.integration.testing.s3.initialization.S3StorageInitSetup;
import io.github.dimkich.integration.testing.s3.model.S3BucketEntry;
import io.github.dimkich.integration.testing.s3.model.S3BucketPresenter;
import io.github.dimkich.integration.testing.s3.model.S3ObjectEntry;
import io.github.dimkich.integration.testing.s3.model.S3ObjectPresenter;
import io.github.dimkich.integration.testing.s3.registry.S3CodecResolver;
import io.github.dimkich.integration.testing.s3.registry.S3KeyConfigResolver;
import io.github.dimkich.integration.testing.s3.registry.S3ObjectRegistry;
import io.github.dimkich.integration.testing.s3.storage.S3BucketCreator;
import io.github.dimkich.integration.testing.s3.storage.S3BucketSetFactory;
import io.github.dimkich.integration.testing.s3.storage.S3DataStorage;
import io.github.dimkich.integration.testing.s3.storage.S3ObjectCache;
import io.github.dimkich.integration.testing.s3.storage.S3Repository;
import io.github.dimkich.integration.testing.s3.storage.S3SeedWriter;
import io.github.dimkich.integration.testing.s3.storage.S3Seeder;
import io.github.dimkich.integration.testing.s3.storage.prefetch.S3ObjectPrefetcherFactory;
import io.minio.MinioClient;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.RuntimeBeanReference;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindHandlerAdvisor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;

import java.util.Set;

/**
 * Spring configuration for S3-compatible storage testing.
 * <p>
 * Connections are declared under {@code integration.testing.s3.connections}; the framework opens
 * its own client for every connection instead of borrowing an application client. For each
 * connection, {@link PostProcessor} registers the whole component graph as Spring beans: the
 * framework client, codec and key resolvers, repository, bucket policy, prefetcher, object cache,
 * seeder and the {@code <name>TestDataStorage} used by XML tests. The storage name is the logical
 * connection name. A connection with a {@code container} block gets its own S3 container started
 * by {@link S3ContainerBootstrapConfig} during the Spring Cloud bootstrap phase; an external
 * endpoint is configured by {@code host} and credentials.
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(S3Properties.class)
@Import({S3BucketSetFactory.class, S3ObjectPrefetcherFactory.class,
        S3Config.PostProcessor.class, S3StorageInitSetup.class})
public class S3Config {

    /**
     * Registers the S3 init type, the object and bucket presenters and the version equality rule.
     * The rule lets the diff engine skip the body of an unchanged object before it is presented,
     * so an unchanged object costs no content traversal.
     *
     * @return test setup module
     */
    @Bean
    TestSetupModule s3TestSetupModule() {
        return new TestSetupModule()
                .addParentType(TestInit.class)
                .addSubTypes(S3StorageInit.class)
                .addDiffPresenter(S3ObjectEntry.class, new S3ObjectPresenter())
                .addDiffPresenter(S3BucketEntry.class, new S3BucketPresenter())
                .addEqualsForType(S3ObjectEntry.class, (before, after) ->
                        before.getEtag() != null && after.getEtag() != null
                                && before.isSameVersion(after));
    }

    /**
     * Registers the binding fix that lets a connection declared without child keys receive the
     * endpoint properties published by the container bootstrap.
     *
     * @return configuration properties bind handler advisor
     */
    @Bean
    ConfigurationPropertiesBindHandlerAdvisor s3ConnectionBindHandlerAdvisor() {
        return new S3ConnectionBindHandlerAdvisor();
    }

    /**
     * Creates the framework client for a configured connection.
     *
     * @param name       logical connection name
     * @param properties S3 module properties
     * @return client bound to the connection settings
     */
    public static MinioClient createClient(String name, S3Properties properties) {
        return properties.getConnection(name).createClient();
    }

    /**
     * Registers the per-connection client, storage components and data storage before the context
     * refreshes.
     * <p>
     * Connection names are read from {@code integration.testing.s3.connections}. When the section
     * is empty, no per-connection beans are registered: connections must be declared explicitly.
     */
    @Setter
    public static class PostProcessor implements BeanDefinitionRegistryPostProcessor, EnvironmentAware {

        private Environment environment;

        @Override
        public void postProcessBeanDefinitionRegistry(@NonNull BeanDefinitionRegistry registry) throws BeansException {
            Set<String> connectionNames = findConnectionNames();
            if (connectionNames.isEmpty()) {
                return;
            }
            String propertiesName = findPropertiesBeanName((ListableBeanFactory) registry);
            for (String connectionName : connectionNames) {
                ConnectionNames.validate("S3", connectionName);
                registerConnectionBeans(registry, new BeanNames(connectionName, propertiesName));
                log.debug("Registered S3 beans for connection '{}'", connectionName);
            }
        }

        @Override
        public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) throws BeansException {
        }

        private void registerConnectionBeans(BeanDefinitionRegistry registry, BeanNames beans) {
            register(registry, beans.connectionProperties, createConnectionPropertiesDef(beans));
            register(registry, beans.client, createClientDef(beans));
            register(registry, beans.keyConfigResolver, createKeyConfigResolverDef(beans));
            register(registry, beans.codecResolver, createCodecResolverDef());
            register(registry, beans.objectRegistry, createObjectRegistryDef(beans));
            register(registry, beans.repository, createRepositoryDef(beans));
            register(registry, beans.bucketCreator, createBucketCreatorDef(beans));
            register(registry, beans.bucketSet, createBucketSetDef(beans));
            register(registry, beans.prefetcher, createPrefetcherDef(beans));
            register(registry, beans.cache, createObjectCacheDef(beans));
            register(registry, beans.writer, createSeedWriterDef(beans));
            register(registry, beans.seeder, createSeederDef(beans));
            register(registry, beans.storage, createStorageDef(beans));
        }

        private Set<String> findConnectionNames() {
            if (environment instanceof ConfigurableEnvironment configurableEnvironment) {
                return ConnectionNames.from(configurableEnvironment, S3Properties.CONNECTIONS_PREFIX);
            }
            throw new IllegalStateException("S3 bean registration requires a ConfigurableEnvironment");
        }

        private String findPropertiesBeanName(ListableBeanFactory beanFactory) {
            String[] names = beanFactory.getBeanNamesForType(S3Properties.class, true, false);
            if (names.length == 0) {
                throw new IllegalStateException("Bean of type " + S3Properties.class.getName() + " is not registered");
            }
            return names[0];
        }

        private BeanDefinition createConnectionPropertiesDef(BeanNames beans) {
            return BeanDefinitionBuilder.rootBeanDefinition(S3ConnectionProperties.class)
                    .setFactoryMethodOnBean("getConnection", beans.properties)
                    .addConstructorArgValue(beans.name)
                    .getBeanDefinition();
        }

        private BeanDefinition createClientDef(BeanNames beans) {
            AbstractBeanDefinition definition = BeanDefinitionBuilder
                    .rootBeanDefinition(S3Config.class)
                    .setFactoryMethod("createClient")
                    .addConstructorArgValue(beans.name)
                    .addConstructorArgReference(beans.properties)
                    .getBeanDefinition();
            definition.setDestroyMethodName("close");
            return definition;
        }

        private BeanDefinition createKeyConfigResolverDef(BeanNames beans) {
            return BeanDefinitionBuilder.genericBeanDefinition(S3KeyConfigResolver.class)
                    .addConstructorArgReference(beans.connectionProperties)
                    .getBeanDefinition();
        }

        private BeanDefinition createCodecResolverDef() {
            AbstractBeanDefinition definition = BeanDefinitionBuilder
                    .genericBeanDefinition(S3CodecResolver.class)
                    .getBeanDefinition();
            definition.setAutowireMode(AbstractBeanDefinition.AUTOWIRE_CONSTRUCTOR);
            return definition;
        }

        private BeanDefinition createObjectRegistryDef(BeanNames beans) {
            return BeanDefinitionBuilder.genericBeanDefinition(S3ObjectRegistry.class)
                    .addConstructorArgReference(beans.keyConfigResolver)
                    .addConstructorArgReference(beans.codecResolver)
                    .getBeanDefinition();
        }

        private BeanDefinition createRepositoryDef(BeanNames beans) {
            return BeanDefinitionBuilder.genericBeanDefinition(S3Repository.class)
                    .addConstructorArgReference(beans.client)
                    .addConstructorArgReference(beans.objectRegistry)
                    .getBeanDefinition();
        }

        private BeanDefinition createBucketCreatorDef(BeanNames beans) {
            return BeanDefinitionBuilder.genericBeanDefinition(S3BucketCreator.class)
                    .addConstructorArgValue(beans.name)
                    .addConstructorArgReference(beans.client)
                    .getBeanDefinition();
        }

        private BeanDefinition createBucketSetDef(BeanNames beans) {
            return BeanDefinitionBuilder.rootBeanDefinition(S3BucketSetFactory.class)
                    .setFactoryMethodOnBean("createBucketSet", beans.bucketSetFactory)
                    .addConstructorArgValue(beans.name)
                    .addConstructorArgReference(beans.client)
                    .addConstructorArgReference(beans.bucketCreator)
                    .getBeanDefinition();
        }

        private BeanDefinition createPrefetcherDef(BeanNames beans) {
            return BeanDefinitionBuilder.rootBeanDefinition(S3ObjectPrefetcherFactory.class)
                    .setFactoryMethodOnBean("createPrefetcher", beans.prefetcherFactory)
                    .addConstructorArgValue(beans.name)
                    .addConstructorArgReference(beans.objectRegistry)
                    .getBeanDefinition();
        }

        private BeanDefinition createObjectCacheDef(BeanNames beans) {
            return BeanDefinitionBuilder.genericBeanDefinition(S3ObjectCache.class)
                    .addConstructorArgReference(beans.repository)
                    .addConstructorArgReference(beans.prefetcher)
                    .addConstructorArgReference(beans.bucketSet)
                    .getBeanDefinition();
        }

        private BeanDefinition createSeedWriterDef(BeanNames beans) {
            return BeanDefinitionBuilder.genericBeanDefinition(S3SeedWriter.class)
                    .addConstructorArgReference(beans.repository)
                    .addConstructorArgReference(beans.bucketSet)
                    .addConstructorArgReference(beans.objectRegistry)
                    .addConstructorArgReference(beans.cache)
                    .addConstructorArgReference(beans.prefetcher)
                    .getBeanDefinition();
        }

        private BeanDefinition createSeederDef(BeanNames beans) {
            return BeanDefinitionBuilder.genericBeanDefinition(S3Seeder.class)
                    .addConstructorArgReference(beans.connectionProperties)
                    .addConstructorArgReference(beans.repository)
                    .addConstructorArgReference(beans.bucketSet)
                    .addConstructorArgReference(beans.cache)
                    .addConstructorArgReference(beans.writer)
                    .getBeanDefinition();
        }

        private BeanDefinition createStorageDef(BeanNames beans) {
            AbstractBeanDefinition definition = BeanDefinitionBuilder
                    .genericBeanDefinition(S3DataStorage.class)
                    .getBeanDefinition();
            definition.setAutowireMode(AbstractBeanDefinition.AUTOWIRE_CONSTRUCTOR);
            definition.getConstructorArgumentValues().addIndexedArgumentValue(0, beans.name);
            definition.getConstructorArgumentValues().addIndexedArgumentValue(1,
                    new RuntimeBeanReference(beans.seeder));
            definition.getConstructorArgumentValues().addIndexedArgumentValue(2,
                    new RuntimeBeanReference(beans.cache));
            definition.getConstructorArgumentValues().addIndexedArgumentValue(3,
                    new RuntimeBeanReference(beans.prefetcher));
            return definition;
        }

        private void register(BeanDefinitionRegistry registry, String name, BeanDefinition definition) {
            if (!registry.containsBeanDefinition(name)) {
                registry.registerBeanDefinition(name, definition);
            }
        }
    }

    /**
     * Derived Spring bean names for a single configured S3 connection.
     */
    static class BeanNames {
        final String name;
        final String properties;
        final String connectionProperties;
        final String client;
        final String keyConfigResolver;
        final String codecResolver;
        final String objectRegistry;
        final String repository;
        final String bucketCreator;
        final String bucketSet;
        final String prefetcher;
        final String cache;
        final String writer;
        final String seeder;
        final String storage;
        final String bucketSetFactory;
        final String prefetcherFactory;

        BeanNames(String name, String properties) {
            this.name = name;
            this.properties = properties;
            this.connectionProperties = name + "S3ConnectionProperties";
            this.client = name + "S3Client";
            this.keyConfigResolver = name + "S3KeyConfigResolver";
            this.codecResolver = name + "S3CodecResolver";
            this.objectRegistry = name + "S3ObjectRegistry";
            this.repository = name + "S3Repository";
            this.bucketCreator = name + "S3BucketCreator";
            this.bucketSet = name + "S3BucketSet";
            this.prefetcher = name + "S3ObjectPrefetcher";
            this.cache = name + "S3ObjectCache";
            this.writer = name + "S3SeedWriter";
            this.seeder = name + "S3Seeder";
            this.storage = name + "TestDataStorage";
            this.bucketSetFactory = S3BucketSetFactory.class.getName();
            this.prefetcherFactory = S3ObjectPrefetcherFactory.class.getName();
        }
    }
}
