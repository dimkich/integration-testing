package io.github.dimkich.integration.testing.redis.model;

import com.moilioncircle.redis.replicator.rdb.datatype.ZSetEntry;
import io.github.dimkich.integration.testing.format.common.map.JsonMapAsEntries;
import io.github.dimkich.integration.testing.redis.serde.RedisDataSchema;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * In-memory representation of a Redis sorted set as a map of member to score.
 * <p>
 * Members are ordered by {@link RedisDataComparator}. Scores are normalized on write so equal
 * numeric values keep one representation. Operations that need the Redis score order use the
 * helpers of this class; the map itself remains the single source of truth for serialization and
 * differences.
 */
@JsonMapAsEntries(entryFormat = JsonMapAsEntries.EntryFormat.KEY_AS_ELEMENT, entriesWrapped = true)
public class RedisZSet extends TreeMap<Object, BigDecimal> implements RedisValue {
    private static final RedisDataComparator MEMBER_COMPARATOR = new RedisDataComparator();
    private static final Comparator<Map.Entry<Object, BigDecimal>> SCORE_ORDER = (first, second) -> {
        int result = first.getValue().compareTo(second.getValue());
        return result != 0 ? result : MEMBER_COMPARATOR.compare(first.getKey(), second.getKey());
    };

    /** Creates an empty sorted set with {@link RedisDataComparator}-ordered members. */
    public RedisZSet() {
        super(MEMBER_COMPARATOR);
    }

    /**
     * Inserts or updates a member decoded from an RDB ZSET entry.
     *
     * @param schema codecs for member values
     * @param entry  raw ZSET entry from the replicator
     */
    public void putEntry(RedisDataSchema schema, ZSetEntry entry) {
        Object member = schema.getValueCodec().deserialize(entry.getElement());
        put(member, BigDecimal.valueOf(entry.getScore()));
    }

    /**
     * Inserts or updates a member with the given score.
     * <p>
     * The score is normalized to a canonical plain form, so {@code 20} and {@code 20.0} are the
     * same stored value.
     *
     * @param member sorted-set member
     * @param score  member score
     * @return previous score for the member, or {@code null}
     */
    @Override
    public BigDecimal put(Object member, BigDecimal score) {
        return super.put(member, normalize(score));
    }

    /**
     * Returns the score of {@code member}, or {@code null} if the member is absent.
     *
     * @param member sorted-set member
     * @return member score, or {@code null}
     */
    public BigDecimal getScore(Object member) {
        return get(member);
    }

    /**
     * Removes a member by value.
     *
     * @param member member to remove
     */
    public void removeMember(Object member) {
        remove(member);
    }

    /**
     * Removes the member with the lowest score, breaking ties by member order.
     */
    public void removeMin() {
        Map.Entry<Object, BigDecimal> min = null;
        for (Map.Entry<Object, BigDecimal> entry : entrySet()) {
            if (min == null || SCORE_ORDER.compare(entry, min) < 0) {
                min = entry;
            }
        }
        if (min != null) {
            remove(min.getKey());
        }
    }

    /**
     * Removes the member with the highest score, breaking ties by member order.
     */
    public void removeMax() {
        Map.Entry<Object, BigDecimal> max = null;
        for (Map.Entry<Object, BigDecimal> entry : entrySet()) {
            if (max == null || SCORE_ORDER.compare(entry, max) > 0) {
                max = entry;
            }
        }
        if (max != null) {
            remove(max.getKey());
        }
    }

    /**
     * Returns entries in Redis sorted-set order: by score, then by member.
     *
     * @return entries sorted by score and member
     */
    public List<Map.Entry<Object, BigDecimal>> entriesByScore() {
        List<Map.Entry<Object, BigDecimal>> entries = new ArrayList<>(entrySet());
        entries.sort(SCORE_ORDER);
        return entries;
    }

    /**
     * Removes entries whose score rank is within the inclusive range.
     *
     * @param start first rank to remove, inclusive
     * @param stop  last rank to remove, inclusive
     */
    public void removeRangeByRank(int start, int stop) {
        if (start > stop || stop < 0 || isEmpty()) {
            return;
        }
        List<Map.Entry<Object, BigDecimal>> ordered = entriesByScore();
        List<Object> members = new ArrayList<>();
        int from = Math.max(0, start);
        int to = Math.min(stop, ordered.size() - 1);
        for (int rank = from; rank <= to; rank++) {
            members.add(ordered.get(rank).getKey());
        }
        members.forEach(this::remove);
    }

    private static BigDecimal normalize(BigDecimal score) {
        if (score == null) {
            return null;
        }
        return new BigDecimal(score.stripTrailingZeros().toPlainString());
    }
}
