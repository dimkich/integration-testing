package io.github.dimkich.integration.testing.redis;

import io.github.dimkich.integration.testing.redis.client.RedisClient;
import io.github.dimkich.integration.testing.redis.client.RedisPipeline;
import io.github.dimkich.integration.testing.redis.config.RedisProperties;
import io.github.dimkich.integration.testing.redis.model.RedisKey;
import io.github.dimkich.integration.testing.redis.registry.RedisDataSchemaRegistry;
import io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deletes keys that a declaration does not contain on one Redis connection.
 * <p>
 * Deletions are queued into a caller-owned pipeline, so a reconciliation sends the removals and
 * the declared writes in one round trip. The undeclared keys are found in the replication mirror,
 * so a large declaration is reconciled without fetching the keyspace and without flushing
 * unrelated data.
 */
@RequiredArgsConstructor
public class RedisKeyValueRemover {
    private final String name;
    private final RedisClient client;
    private final RedisInMemoryStore memStore;
    private final RedisDataSchemaRegistry registry;
    private final RedisProperties properties;

    /**
     * Resolves a declared key the same way the replication mirror resolves raw keys: the logical
     * database is attached only for connections that track several databases.
     *
     * @param declaredKey key from the declaration
     * @return resolved key identity
     */
    RedisKey toRedisKey(Object declaredKey) {
        Object key = declaredKey;
        Integer db = null;
        if (declaredKey instanceof RedisKey redisKey) {
            key = redisKey.getKey();
            db = redisKey.getDb();
        }
        RedisProperties.Connection connection = properties.getConnection(name);
        boolean multipleDatabases = connection.getMultipleDatabases() != null
                && connection.getMultipleDatabases();
        if (!multipleDatabases) {
            db = null;
        } else if (db == null) {
            db = client.getDefaultDatabase();
        }
        RedisKey redisKey = new RedisKey();
        redisKey.setKey(key);
        redisKey.setDb(db);
        return redisKey;
    }

    /**
     * Queues {@code DEL} for the given keys, grouped by logical database.
     *
     * @param keys     keys to delete; no-op when empty
     * @param pipeline pipeline owned by the caller
     */
    void delete(List<RedisKey> keys, RedisPipeline pipeline) {
        if (keys.isEmpty()) {
            return;
        }
        SerdeCodec<Object, TestSerdeContext> keyCodec = registry.findKeyCodec(name);
        int defaultDatabase = client.getDefaultDatabase();
        Map<Integer, List<byte[]>> byDatabase = new LinkedHashMap<>();
        for (RedisKey key : keys) {
            int db = key.getDb() == null ? defaultDatabase : key.getDb();
            byDatabase.computeIfAbsent(db, k -> new ArrayList<>()).add(keyCodec.serialize(key.getKey()));
        }
        byDatabase.forEach((db, rawKeys) -> {
            pipeline.select(db);
            pipeline.del(rawKeys.toArray(new byte[0][]));
        });
    }

    /**
     * Flushes the server and clears the mirror immediately.
     *
     * @return {@code true} when the storage was not empty
     */
    boolean clearAll() {
        if (memStore.isEmpty()) {
            return false;
        }
        client.flushAll();
        memStore.flushAll();
        return true;
    }
}
