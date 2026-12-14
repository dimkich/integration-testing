package io.github.dimkich.integration.testing.zookeeper;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.initialization.InitializationService;
import io.github.dimkich.integration.testing.message.ExceptionMessageNormalizers;
import io.github.dimkich.integration.testing.serde.SerdeManager;
import io.github.dimkich.integration.testing.storage.diff.ObjectsDifference;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionProcessor;
import io.github.dimkich.integration.testing.wait.completion.WaitCompletionList;
import io.github.dimkich.integration.testing.zookeeper.ZookeeperWaitCompletion;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperBatchProbe;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperMultiWriterProbe;
import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperSessionProbe;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperConnectionProperties;
import io.github.dimkich.integration.testing.zookeeper.config.ZookeeperRootResolver;
import io.github.dimkich.integration.testing.zookeeper.config.container.ZookeeperContainerProbe;
import io.github.dimkich.integration.testing.zookeeper.facade.ZookeeperConfigProbe;
import io.github.dimkich.integration.testing.zookeeper.facade.ZookeeperFailureProbe;
import io.github.dimkich.integration.testing.zookeeper.facade.ZookeeperModelProbe;
import io.github.dimkich.integration.testing.zookeeper.facade.ZookeeperRequestProbe;
import io.github.dimkich.integration.testing.zookeeper.facade.ZookeeperTestFacade;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathPolicy;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperReservedPaths;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRoot;
import io.github.dimkich.integration.testing.zookeeper.registry.ZookeeperSchemaProbe;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperBarrierProbe;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperCacheProbe;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperModeProbe;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperSeeder;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperTestDataStorage;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperTreeReader;
import io.github.dimkich.integration.testing.zookeeper.storage.ZookeeperWaitCompletionProbe;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooKeeper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@Configuration
@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
public class ZookeeperTestConfig {

    @Bean(destroyMethod = "close")
    ZooKeeper sutZooKeeper(
            @Value("${integration.testing.zookeeper.connections.zk.connect-string}") String connectString)
            throws IOException, InterruptedException {
        CountDownLatch connected = new CountDownLatch(1);
        ZooKeeper zooKeeper = new ZooKeeper(connectString, 30000, event -> {
            if (event.getType() == Watcher.Event.EventType.None
                    && event.getState() == Watcher.Event.KeeperState.SyncConnected) {
                connected.countDown();
            }
        });
        if (!connected.await(10, TimeUnit.SECONDS)) {
            zooKeeper.close();
            throw new IllegalStateException("SUT ZooKeeper client is not connected to " + connectString);
        }
        return zooKeeper;
    }

    @Bean
    ZookeeperTestFacade zookeeperTestFacade(ZooKeeper sutZooKeeper) {
        return new ZookeeperTestFacade(sutZooKeeper);
    }

    @Bean
    ZookeeperFailureProbe zookeeperFailureProbe(
            @Qualifier("zkZookeeperClient") ZookeeperClient client,
            @Qualifier("zkTreeReader") ZookeeperTreeReader reader,
            @Qualifier("zkSeeder") ZookeeperSeeder seeder,
            @Qualifier("zkTestDataStorage") ZookeeperTestDataStorage storage,
            @Qualifier("zkZookeeperConnectionProperties") ZookeeperConnectionProperties connection) {
        return new ZookeeperFailureProbe(client, reader, seeder, storage, connection);
    }

    @Bean
    ZookeeperRequestProbe zookeeperRequestProbe(
            @Qualifier("zkZookeeperClient") ZookeeperClient client,
            @Qualifier("zkZookeeperConnectionProperties") ZookeeperConnectionProperties connection,
            @Qualifier("zkPathSchemaRegistry") ZookeeperNodeSerde codec,
            @Qualifier("zkPathSchemaRegistry") ZookeeperPathPolicy policy,
            @Qualifier("zkZookeeperRoot") ZookeeperRoot root,
            ZookeeperReservedPaths reservedPaths,
            ObjectsDifference objectsDifference,
            InitializationService initializationService) {
        return new ZookeeperRequestProbe(client, connection, codec, policy, root, reservedPaths,
                objectsDifference, initializationService);
    }

    @Bean
    ZookeeperConfigProbe zookeeperConfigProbe(ZookeeperRootResolver rootResolver) {
        return new ZookeeperConfigProbe(rootResolver);
    }

    @Bean
    ZookeeperContainerProbe zookeeperContainerProbe() {
        return new ZookeeperContainerProbe();
    }

    @Bean
    ZookeeperSchemaProbe zookeeperSchemaProbe(SerdeManager serdeManager,
                                              FieldExclusionProcessor fieldExclusionProcessor,
                                              ZookeeperReservedPaths reservedPaths) {
        return new ZookeeperSchemaProbe(serdeManager, fieldExclusionProcessor, reservedPaths);
    }

    @Bean
    ZookeeperModelProbe zookeeperModelProbe(@Qualifier("zkPathSchemaRegistry") ZookeeperNodeSerde codec,
                                            @Qualifier("zkPathSchemaRegistry") ZookeeperPathPolicy policy,
                                            ZookeeperReservedPaths reservedPaths,
                                            ZookeeperRootResolver rootResolver) {
        return new ZookeeperModelProbe(codec, policy, reservedPaths, rootResolver);
    }

    @Bean
    ZookeeperBarrierProbe zookeeperBarrierProbe() {
        return new ZookeeperBarrierProbe();
    }

    @Bean
    ZookeeperWaitCompletionProbe zookeeperWaitCompletionProbe(
            List<ZookeeperWaitCompletion> completions,
            WaitCompletionList waitCompletion) {
        return new ZookeeperWaitCompletionProbe(completions, waitCompletion);
    }

    @Bean
    ZookeeperModeProbe zookeeperModeProbe() {
        return new ZookeeperModeProbe();
    }

    @Bean
    ZookeeperBatchProbe zookeeperBatchProbe() {
        return new ZookeeperBatchProbe();
    }

    @Bean
    ZookeeperMultiWriterProbe zookeeperMultiWriterProbe() {
        return new ZookeeperMultiWriterProbe();
    }

    @Bean
    ZookeeperSessionProbe zookeeperSessionProbe(
            @Qualifier("zkZookeeperConnectionProperties") ZookeeperConnectionProperties connection) {
        return new ZookeeperSessionProbe(connection);
    }

    @Bean
    ZookeeperCacheProbe zookeeperCacheProbe(@Qualifier("zkZookeeperRoot") ZookeeperRoot root,
                                            @Qualifier("zkPathSchemaRegistry") ZookeeperNodeSerde codec) {
        return new ZookeeperCacheProbe(root, codec);
    }

    @Bean
    TestSetupModule zookeeperTestDtoSetupModule() {
        return new TestSetupModule()
                .addSubTypes(ZookeeperTestDto.class, InterruptedException.class,
                        KeeperException.UnknownSessionException.class)
                .addExceptionMessageNormalizer(ExceptionMessageNormalizers.zookeeper());
    }
}
