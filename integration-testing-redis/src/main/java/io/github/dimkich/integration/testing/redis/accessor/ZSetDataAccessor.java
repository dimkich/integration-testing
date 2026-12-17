package io.github.dimkich.integration.testing.redis.accessor;

import io.github.dimkich.integration.testing.redis.client.RedisPipeline;
import io.github.dimkich.integration.testing.redis.client.ScoredMember;
import io.github.dimkich.integration.testing.redis.model.RedisZSet;
import io.github.dimkich.integration.testing.redis.serde.RedisDataSchema;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@link RedisDataAccessor} that writes {@link RedisZSet} values to Redis.
 * <p>
 * Replaces the target key atomically: deletes the key, then populates it with
 * {@code ZADD} using the value codec from {@link RedisDataSchema} for members and
 * each entry's score from the model.
 */
public class ZSetDataAccessor implements RedisDataAccessor<RedisZSet> {

    /** {@inheritDoc} */
    @Override
    public Class<RedisZSet> getSupportedClass() {
        return RedisZSet.class;
    }

    /**
     * Writes a sorted set to Redis, replacing any existing value at {@code key}.
     * <p>
     * Empty sets only delete the key. Non-empty sets are stored with {@code ZADD};
     * members are serialized with the schema value codec and scores are taken from
     * each map entry.
     *
     * @param key      serialized Redis key
     * @param data     sorted-set members and scores to store
     * @param pipeline pipeline used for commands
     * @param schema   codec for member values
     */
    @Override
    public void store(byte[] key, RedisZSet data, RedisPipeline pipeline, RedisDataSchema schema) {
        pipeline.del(key);
        if (data.isEmpty()) {
            return;
        }

        List<ScoredMember> members = new ArrayList<>(data.size());
        for (Map.Entry<Object, BigDecimal> entry : data.entrySet()) {
            members.add(new ScoredMember(
                    schema.getValueCodec().serialize(entry.getKey()),
                    entry.getValue().doubleValue()));
        }

        pipeline.zAdd(key, members);
    }
}
