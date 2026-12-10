package io.github.dimkich.integration.testing.redis;

import io.github.dimkich.integration.testing.redis.client.RedisClient;
import io.github.dimkich.integration.testing.redis.client.RedisPipeline;
import io.github.dimkich.integration.testing.redis.model.RedisEntry;
import io.github.dimkich.integration.testing.redis.model.RedisKey;
import io.github.dimkich.integration.testing.redis.model.RedisValue;
import io.github.dimkich.integration.testing.redis.registry.RedisDataSchemaMetadata;
import io.github.dimkich.integration.testing.redis.registry.RedisDataSchemaRegistry;
import io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore;
import io.github.dimkich.integration.testing.storage.diff.model.DiffEntry;
import io.github.dimkich.integration.testing.storage.diff.model.DiffTextKey;
import io.github.dimkich.integration.testing.util.FastPath;
import lombok.RequiredArgsConstructor;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reconciles one Redis connection with a {@code KeyValueStorageInit} declaration.
 * <p>
 * A full apply deletes the keys absent from the declaration and writes the declaration delta,
 * the declared keys changed by the application since the previous apply, and the declared keys
 * that must always be rewritten (TTL or ignored schema). Removals and writes go through one
 * caller-owned pipeline, so a full apply costs one round trip. An additive apply, used by test
 * parts, writes only the entries of its own declaration.
 * <p>
 * The declared map is indexed once per declaration, so a repeated full apply of a large
 * declaration does not scan it for dirty and always-write keys.
 * <p>
 * The mirror version at the last snapshot lets an unchanged test skip the snapshot and diff
 * entirely.
 */
@RequiredArgsConstructor
public class RedisKeyValueSeeder {
    private final String name;
    private final RedisClient client;
    private final RedisInMemoryStore memStore;
    private final RedisDataSchemaRegistry registry;
    private final RedisKeyValueWriter writer;
    private final RedisKeyValueRemover remover;

    /**
     * Display keys that the application changed since the last full apply. A full apply writes a
     * declared key again only when the key is in this set, when its declaration changed, or when
     * the value must always be rewritten (TTL, ignored schema).
     */
    private final Set<String> dirtyKeys = new LinkedHashSet<>();
    /**
     * Whether the server was fully flushed since the last full apply. The whole declaration must
     * then be written, because the delta would leave the flushed entries missing.
     */
    private boolean flushRequired;
    /**
     * Whether a full declaration was applied for the current leaf. Only then may the baseline be
     * refreshed because of changes made by later initializers; a part stays additive.
     */
    private boolean fullApplyPending;
    /**
     * Whether a test started but its diff did not complete. The next full apply then writes the
     * whole declaration, because the dirty-key set may be incomplete.
     */
    private boolean diffPending;
    /**
     * Mirror version at the last taken snapshot. When the mirror did not change, the diff is
     * empty and no full snapshot is needed.
     */
    private long baselineVersion;

    /**
     * Declaration the index fields below were built for. The state map is copied when the
     * declaration changes, so identity is a reliable change marker.
     */
    private Map<Object, Object> indexedDeclaration;
    /** Declared keys resolved for the mirror lookup. */
    private Set<RedisKey> declaredKeys;
    /** Declared entries by display key, used to restore the dirty declared keys. */
    private Map<String, Map.Entry<Object, Object>> declaredByDisplayKey;
    /** Entries rewritten on every full apply: TTL entries and entries of ignored schemas. */
    private List<Map.Entry<Object, Object>> alwaysWriteEntries;

    /**
     * Purges expired keys in the mirror and on the server for the new virtual time.
     *
     * @param dateTime new "current" time for TTL evaluation and purge
     */
    public void purgeExpired(ZonedDateTime dateTime) {
        memStore.updateTimeAndPurge(dateTime, client);
    }

    /**
     * Flushes the server and clears the mirror immediately. The next full apply writes the whole
     * declaration, because the flush removed the declared entries too.
     *
     * @return {@code true} when the storage was not empty
     */
    public boolean clearAll() {
        if (!remover.clearAll()) {
            return false;
        }
        flushRequired = true;
        return true;
    }

    /**
     * Applies a declaration to the connection.
     * <p>
     * A full apply removes the undeclared keys and writes the declaration delta plus the keys
     * changed by the application. An additive apply writes only the entries of its own
     * declaration and removes nothing.
     *
     * @param declared         complete declared state
     * @param changed          entries new or changed since the previous declaration
     * @param removeUnexpected whether entries absent from the declaration are removed
     * @return {@code true} when at least one key was written or deleted
     */
    public boolean applyInit(Map<Object, Object> declared, Map<Object, Object> changed, boolean removeUnexpected) {
        if (!removeUnexpected) {
            return apply(List.of(), changed);
        }
        index(declared);
        fullApplyPending = true;
        boolean applied = apply(memStore.findUndeclared(declaredKeys), declaredToWrite(changed));
        dirtyKeys.clear();
        flushRequired = false;
        diffPending = false;
        return applied;
    }

    /**
     * Marks that a test started. If its diff does not complete, the next full apply writes the
     * whole declaration because the dirty-key set may be incomplete.
     *
     * @return {@code true} when the baseline must be refreshed because a full apply happened and
     *         the mirror changed since the last snapshot
     */
    public boolean beforeTest() {
        diffPending = true;
        if (!fullApplyPending) {
            return false;
        }
        fullApplyPending = false;
        return memStore.getVersion() != baselineVersion;
    }

    /**
     * Remembers the mirror version that the current snapshot corresponds to.
     */
    public void snapshotTaken() {
        baselineVersion = memStore.getVersion();
    }

    /**
     * @return {@code true} when the mirror did not change since the last snapshot
     */
    public boolean versionUnchanged() {
        return memStore.getVersion() == baselineVersion;
    }

    /**
     * Remembers the keys changed by the test, so the next full apply can restore only those
     * declared entries, and marks the diff as complete.
     *
     * @param diff difference computed for the test
     */
    public void diffTaken(List<DiffEntry> diff) {
        for (DiffEntry entry : diff) {
            if (entry.key() instanceof DiffTextKey textKey) {
                dirtyKeys.add(textKey.text());
            }
        }
        diffPending = false;
    }

    /**
     * Sends the removals and writes through one pipeline, then updates the mirror.
     *
     * @param extraKeys keys absent from the declaration
     * @param entries   declared entries to write
     * @return {@code true} when at least one command was queued
     */
    private boolean apply(List<RedisKey> extraKeys, Map<Object, Object> entries) {
        if (extraKeys.isEmpty() && entries.isEmpty()) {
            return false;
        }
        try (RedisPipeline pipeline = client.pipeline()) {
            remover.delete(extraKeys, pipeline);
            writer.write(entries, pipeline);
            pipeline.select(client.getDefaultDatabase());
        }
        memStore.removeKeys(extraKeys);
        return true;
    }

    /**
     * Selects the declared entries a full apply must write: the declaration delta, the dirty
     * declared keys and the always-write entries. The changed map is copied only when an entry
     * is added, so a full apply that restores nothing does not copy it.
     *
     * @param changed entries new or changed since the previous declaration
     * @return entries to write
     */
    private Map<Object, Object> declaredToWrite(Map<Object, Object> changed) {
        if (flushRequired || diffPending) {
            return indexedDeclaration;
        }
        Map<Object, Object> toWrite = null;
        for (String dirtyKey : dirtyKeys) {
            Map.Entry<Object, Object> entry = declaredByDisplayKey.get(dirtyKey);
            if (entry == null) {
                continue;
            }
            if (toWrite == null) {
                toWrite = new LinkedHashMap<>(changed);
            }
            toWrite.put(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<Object, Object> entry : alwaysWriteEntries) {
            if (toWrite == null) {
                toWrite = new LinkedHashMap<>(changed);
            }
            toWrite.putIfAbsent(entry.getKey(), entry.getValue());
        }
        return toWrite == null ? changed : toWrite;
    }

    /**
     * Builds the declared-key index once per declaration.
     *
     * @param declared complete declared state
     */
    private void index(Map<Object, Object> declared) {
        if (declared == indexedDeclaration) {
            return;
        }
        int capacity = FastPath.hashCapacity(declared.size());
        Set<RedisKey> keys = new HashSet<>(capacity);
        Map<String, Map.Entry<Object, Object>> byDisplayKey = new HashMap<>(capacity);
        List<Map.Entry<Object, Object>> alwaysWrite = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : declared.entrySet()) {
            RedisKey redisKey = remover.toRedisKey(entry.getKey());
            keys.add(redisKey);
            byDisplayKey.put(redisKey.getDisplayKey(), entry);
            if (mustAlwaysWrite(entry.getKey(), entry.getValue())) {
                alwaysWrite.add(entry);
            }
        }
        indexedDeclaration = declared;
        declaredKeys = keys;
        declaredByDisplayKey = byDisplayKey;
        alwaysWriteEntries = alwaysWrite;
    }

    private boolean mustAlwaysWrite(Object declaredKey, Object value) {
        Object rawKey = declaredKey instanceof RedisKey redisKey ? redisKey.getKey() : declaredKey;
        RedisDataSchemaMetadata metadata = registry.findSchema(name, rawKey.toString());
        if (metadata.isIgnore()) {
            return true;
        }
        return hasTtl(value);
    }

    private boolean hasTtl(Object value) {
        if (!(value instanceof RedisEntry entry)) {
            return false;
        }
        if (entry.getTtl() != null || entry.getExpireAt() != null) {
            return true;
        }
        Object data = entry.getData();
        if (data instanceof RedisValue redisValue) {
            return redisValue.nestedEntries().anyMatch(nested -> hasTtl(nested.getValue()));
        }
        return false;
    }
}
