package io.github.dimkich.integration.testing.redis.model;

import com.moilioncircle.redis.replicator.rdb.datatype.Stream;
import io.github.dimkich.integration.testing.format.common.map.JsonMapAsEntries;
import io.github.dimkich.integration.testing.redis.serde.RedisDataSchema;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * In-memory representation of a Redis stream: an ordered map of entry id to fields.
 * <p>
 * Entries appended from RDB replication have field names and values decoded with the schema's
 * {@link RedisDataSchema#getValueCodec() value codec}.
 */
@JsonMapAsEntries(entryFormat = JsonMapAsEntries.EntryFormat.KEY_AS_ATTRIBUTE, entriesWrapped = true)
public class RedisStream extends TreeMap<String, Map<Object, Object>> implements RedisValue {

    /**
     * Appends a decoded stream entry from an RDB replication event.
     *
     * @param schema codecs for stream field names and values
     * @param entry  raw stream entry from the replicator
     */
    public void addEntry(RedisDataSchema schema, Stream.Entry entry) {
        Map<Object, Object> decodedFields = new LinkedHashMap<>();
        entry.getFields().forEach((f, v) -> {
            Object field = schema.getValueCodec().deserialize(f);
            Object value = schema.getValueCodec().deserialize(v);
            decodedFields.put(field, value);
        });
        put(entry.getId().toString(), decodedFields);
    }
}
