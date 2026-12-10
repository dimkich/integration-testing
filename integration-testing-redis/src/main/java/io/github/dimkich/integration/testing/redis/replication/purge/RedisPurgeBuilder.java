package io.github.dimkich.integration.testing.redis.replication.purge;

import io.github.dimkich.integration.testing.redis.model.RedisEntry;
import io.github.dimkich.integration.testing.redis.model.RedisHash;
import io.github.dimkich.integration.testing.redis.model.RedisKey;
import io.github.dimkich.integration.testing.redis.model.RedisValue;
import io.github.dimkich.integration.testing.redis.registry.RedisDataSchemaRegistry;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

/**
 * Scans in-memory Redis entries at a virtual clock and collects keys and hash fields whose TTL has expired.
 * <p>
 * Used by {@link io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore#updateTimeAndPurge}
 * to mirror TTL eviction on the backing Redis instance after a test time shift.
 *
 * @see RedisPurgeTask
 * @see RedisDbPurgeTask
 */
public class RedisPurgeBuilder {
    private final ZonedDateTime now;
    private final SerdeCodec<Object, TestSerdeContext> keyCodec;
    private final int defaultDb;
    private final RedisPurgeTask globalTask;

    /**
     * @param storageName connection name used for schema and key-codec lookup
     * @param registry    schema registry for the storage
     * @param now         virtual time at which TTLs are evaluated
     * @param defaultDb   logical database used when a key has no explicit index
     */
    public RedisPurgeBuilder(String storageName, RedisDataSchemaRegistry registry, ZonedDateTime now, int defaultDb) {
        this.now = now;
        this.keyCodec = registry.findKeyCodec(storageName);
        this.defaultDb = defaultDb;
        this.globalTask = new RedisPurgeTask(storageName, registry, this.keyCodec);
    }

    /**
     * Evaluates TTL on {@code rootEntry} and its nested hash fields; expired entries are queued for deletion.
     *
     * @param redisKey  key metadata (database, ignore flag, logical key)
     * @param rootEntry root value entry whose {@link RedisEntry#isExpired} drives expiry detection
     */
    public void addCandidate(RedisKey redisKey, RedisEntry rootEntry) {
        int db = (redisKey.getDb() != null) ? redisKey.getDb() : defaultDb;
        if (rootEntry.isExpired(now)) {
            // The whole key expires: per-field deletions would only repeat the same DELETE.
            globalTask.getOrCreateDbTask(db).addKey(keyCodec.serialize(redisKey.getKey()));
            return;
        }
        if (rootEntry.getData() instanceof RedisValue structuralValue) {
            int totalSize = (structuralValue instanceof RedisHash hash) ? hash.size() : 0;
            List<Object> expiredFields = structuralValue.nestedEntries()
                    .filter(entry -> entry.getValue().isExpired(now))
                    .map(Map.Entry::getKey)
                    .toList();
            if (expiredFields.isEmpty()) {
                return;
            }
            RedisDbPurgeTask dbTask = globalTask.getOrCreateDbTask(db);
            expiredFields.forEach(field -> dbTask.addHashField(redisKey, field, totalSize));
        }
    }

    /** @return aggregated purge task ready for execution against a Redis connection */
    public RedisPurgeTask build() {
        return globalTask;
    }
}