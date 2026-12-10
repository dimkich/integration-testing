package io.github.dimkich.integration.testing.redis.facade;

import io.github.dimkich.integration.testing.redis.client.RedisClient;
import io.github.dimkich.integration.testing.redis.client.RedisPipeline;
import lombok.RequiredArgsConstructor;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Test-only decorator that counts pipelines opened by a framework client. A pipeline is the only
 * way the framework talks to Redis during initialization, so the counter proves that an
 * operation opens no network round trip.
 * <p>
 * Not part of the production API. Installed by {@link RedisPipelineCounterProcessor}.
 */
@RequiredArgsConstructor
public class RedisPipelineCounter implements RedisClient {
    private final RedisClient delegate;
    private final AtomicLong pipelines = new AtomicLong();

    @Override
    public String getName() {
        return delegate.getName();
    }

    @Override
    public int getDefaultDatabase() {
        return delegate.getDefaultDatabase();
    }

    @Override
    public Object execute(byte[] command, byte[]... args) {
        return delegate.execute(command, args);
    }

    @Override
    public void select(int database) {
        delegate.select(database);
    }

    @Override
    public void flushAll() {
        delegate.flushAll();
    }

    @Override
    public void configSet(String parameter, String value) {
        delegate.configSet(parameter, value);
    }

    @Override
    public void publish(byte[] channel, byte[] message) {
        delegate.publish(channel, message);
    }

    @Override
    public RedisPipeline pipeline() {
        pipelines.incrementAndGet();
        return delegate.pipeline();
    }

    @Override
    public void close() {
        delegate.close();
    }

    /**
     * @return number of pipelines opened since the last reset
     */
    public long pipelineCount() {
        return pipelines.get();
    }

    /** Resets the counter. */
    public void resetPipelineCount() {
        pipelines.set(0);
    }
}
