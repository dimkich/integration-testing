package io.github.dimkich.integration.testing.redis.facade;

import com.moilioncircle.redis.replicator.Replicator;
import io.github.dimkich.integration.testing.redis.replication.RedisSyncBarrier;
import io.github.dimkich.integration.testing.redis.replication.RedisSyncState;
import lombok.NonNull;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import static org.mockito.Mockito.*;

@Component
public class RedisReplicatorSpyProcessor implements BeanPostProcessor {
    @Override
    public Object postProcessAfterInitialization(@NonNull Object bean, @NonNull String beanName) {
        if (bean instanceof Replicator && "snapshotReplicator".equals(beanName)) {
            return mock(Replicator.class);
        }
        if (bean instanceof RedisSyncBarrier && "snapshotSyncBarrier".equals(beanName)) {
            RedisSyncBarrier spyBarrier = spy((RedisSyncBarrier) bean);
            doNothing().when(spyBarrier).triggerAndAwait(anyLong());
            return spyBarrier;
        }
        if (bean instanceof RedisSyncState && "snapshotSyncState".equals(beanName)) {
            RedisSyncState spyState = spy((RedisSyncState) bean);
            doNothing().when(spyState).awaitActive(anyLong());
            return spyState;
        }
        return bean;
    }
}
