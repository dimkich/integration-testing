package io.github.dimkich.integration.testing.redis;

import io.github.dimkich.integration.testing.redis.accessor.RedisAccessorCoordinator;
import io.github.dimkich.integration.testing.redis.client.RedisClient;
import io.github.dimkich.integration.testing.redis.client.RedisPipeline;
import io.github.dimkich.integration.testing.redis.model.RedisKey;
import io.github.dimkich.integration.testing.redis.registry.RedisDataSchemaRegistry;
import io.github.dimkich.integration.testing.redis.serde.RedisDataSchema;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes declared key-value entries to one Redis connection.
 * <p>
 * Entries are grouped by logical database and queued into a caller-owned pipeline, so a whole
 * fixture is transferred without a round trip per entry or per database.
 */
@RequiredArgsConstructor
public class RedisKeyValueWriter {
    private final String name;
    private final RedisClient client;
    private final RedisDataSchemaRegistry registry;
    private final RedisAccessorCoordinator accessorCoordinator;

    /**
     * Queues the given entries.
     *
     * @param map      entries to write; no-op when {@code null} or empty
     * @param pipeline pipeline owned by the caller
     */
    void write(Map<Object, Object> map, RedisPipeline pipeline) {
        if (map == null || map.isEmpty()) {
            return;
        }

        int defaultDatabase = client.getDefaultDatabase();
        Map<Integer, List<Map.Entry<Object, Object>>> byDatabase = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> entry : map.entrySet()) {
            int db = defaultDatabase;
            if (entry.getKey() instanceof RedisKey redisKey && redisKey.getDb() != null) {
                db = redisKey.getDb();
            }
            byDatabase.computeIfAbsent(db, key -> new ArrayList<>()).add(entry);
        }

        byDatabase.forEach((db, entries) -> {
            pipeline.select(db);
            storeEntries(entries, pipeline);
        });
    }

    private void storeEntries(List<Map.Entry<Object, Object>> entries, RedisPipeline pipeline) {
        SerdeCodec<Object, TestSerdeContext> keyCodec = registry.findKeyCodec(name);
        for (Map.Entry<Object, Object> entry : entries) {
            Object key = entry.getKey();
            if (key instanceof RedisKey redisKey) {
                key = redisKey.getKey();
            }
            byte[] keyRaw = keyCodec.serialize(key);
            RedisDataSchema schema = registry.findSchema(name, key.toString()).getSchema();
            accessorCoordinator.store(keyRaw, entry.getValue(), pipeline, schema);
        }
    }
}
