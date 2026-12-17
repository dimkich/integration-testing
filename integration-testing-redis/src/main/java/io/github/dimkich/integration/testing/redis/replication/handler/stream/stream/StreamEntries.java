package io.github.dimkich.integration.testing.redis.replication.handler.stream.stream;

import io.github.dimkich.integration.testing.redis.model.RedisStream;
import io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore;

import java.nio.charset.StandardCharsets;

/**
 * Entry-level operations shared by stream command handlers.
 * <p>
 * {@code XDEL} and {@code XDELEX} differ only in the command syntax; both drop entries by id, so
 * the handlers delegate here instead of duplicating the removal logic.
 */
final class StreamEntries {

    private StreamEntries() {
    }

    /**
     * Removes the given stream entries from the in-memory state.
     *
     * @param store in-memory store to mutate
     * @param key   raw Redis key bytes
     * @param ids   stream entry ids to delete
     */
    static void removeByIds(RedisInMemoryStore store, byte[] key, byte[][] ids) {
        store.compute(key, RedisStream.class, (schema, stream) -> {
            for (byte[] id : ids) {
                stream.remove(new String(id, StandardCharsets.UTF_8));
            }
        });
    }
}
