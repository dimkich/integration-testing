package io.github.dimkich.integration.testing.redis.facade;

import com.moilioncircle.redis.replicator.Replicator;
import com.moilioncircle.redis.replicator.cmd.Command;
import com.moilioncircle.redis.replicator.cmd.impl.PingCommand;
import com.moilioncircle.redis.replicator.event.Event;
import io.github.dimkich.integration.testing.redis.RedisTestDataStorage;
import io.github.dimkich.integration.testing.redis.config.RedisProperties;
import io.github.dimkich.integration.testing.redis.replication.RedisSyncBarrier;
import io.github.dimkich.integration.testing.redis.replication.RedisSyncState;
import io.github.dimkich.integration.testing.redis.replication.event.listener.RedisSyncStateDelegator;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springframework.stereotype.Component;

import static org.mockito.Mockito.mock;

@RequiredArgsConstructor
@Component("redisReplicationMockFacade")
public class RedisReplicationMockFacade {
    private final TestDataStorages testDataStorages;
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    private final RedisSyncStateDelegator snapshotSyncStateDelegator;
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    private final RedisSyncState snapshotSyncState;
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    private final RedisSyncBarrier snapshotSyncBarrier;
    private final RedisProperties redisProperties;
    private final Replicator replicatorMock = mock(Replicator.class);

    private boolean isStreamMode;

    @PostConstruct
    public void init() {
        snapshotSyncStateDelegator.switchToSnapshot();
        isStreamMode = false;
        testDataStorages.getTestDataStorage("snapshot", RedisTestDataStorage.class).markAffected();
    }

    @SneakyThrows
    public RedisProperties.Connection connection(String name) {
        return redisProperties.getConnection(name);
    }

    public void event(Event event) {
        if (event.getClass() == PingCommand.class) {
            return;
        }
        if (event instanceof Command && !isStreamMode) {
            snapshotSyncStateDelegator.switchToStream();
            isStreamMode = true;
        } else if (!(event instanceof Command) && isStreamMode) {
            snapshotSyncStateDelegator.switchToSnapshot();
            isStreamMode = false;
        }

        snapshotSyncStateDelegator.onEvent(replicatorMock, event);
        snapshotSyncState.throwFatalError();
        snapshotSyncBarrier.triggerAndAwait(redisProperties.getSyncBarrierTimeoutMs());
    }
}
