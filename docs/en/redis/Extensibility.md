Customizing and Extending the Framework via Java
=================================================

[Russian version](../../ru/redis/Extensibility.md)

The `integration-testing-redis` module is designed as an extensible system. If your
application uses proprietary Redis clients, custom serialization protocols, or specific
database modules (e.g., RedisJSON), you can easily teach the framework to work with them.

All custom components are registered as standard Spring beans (`@Component` or `@Bean`)
and are automatically wired into the framework's data processing pipeline.

Custom Serialization Formats
----------------------------

If the standard core providers (`string`, `bytes`, `json`, ...) are insufficient, a component
source can be your own Spring Data `RedisSerializer` or Redisson `Codec`, or you can write a
custom `TestSerdeAdapter` — see the "Source Adapters" section below. `SerdeCodec<V, C>` is the
framework's generic byte codec interface (serialization and deserialization), where `V` is the
value type and `C` is the context. You can implement it and select it through `type` or `bean-ref`;
standard sources such as `RedisSerializer` or a Redisson `Codec` are usually enough. Configure a
stateful codec as a bean (`bean-ref`): with `type` it is instantiated separately for each direction.

### Custom Serializer (Spring Data `RedisSerializer`)

A serializer converts Java objects to and from bytes. For example, Snappy-compressed strings:

```java
package com.example.redis.serializer;

import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.lang.Nullable;
import org.xerial.snappy.Snappy;

import java.nio.charset.StandardCharsets;

public class SnappyStringSerializer implements RedisSerializer<Object> {

    @Override
    public byte[] serialize(@Nullable Object object) {
        if (object == null) return null;
        try {
            return Snappy.compress(object.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new RuntimeException("Data compression error", e);
        }
    }

    @Override
    public Object deserialize(@Nullable byte[] data) {
        if (data == null || data.length == 0) return null;
        try {
            return new String(Snappy.uncompress(data), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("Data decompression error", e);
        }
    }
}
```

### Schema Component from a Custom Serializer

A schema is assembled from three components (`value`/`hash-key`/`hash-value`), and each of them can
use your serializer as its source. For example, compress values with Snappy and keep hash
field keys as plain strings:

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          schemas:
            "compressed:":
              value:
                type: "com.example.redis.serializer.SnappyStringSerializer"
              hash-key:
                type: string
              hash-value:
                type: "com.example.redis.serializer.SnappyStringSerializer"
```

Custom Data Persistence Strategies (`RedisDataAccessor`)
--------------------------------------------------------

If you have created a custom data type implementing the `RedisValue` interface (e.g.,
`CustomBloomFilter`), the framework needs instructions on how to write it to Redis.
Implement `RedisDataAccessor<D>` for this purpose. An accessor is selected by the exact value class
(`getSupportedClass()`); if none matches, writing fails with `No accessor registered for <class>`.

### Example: Accessor for a Custom Type

```java
package com.example.redis.accessor;

import io.github.dimkich.integration.testing.redis.accessor.RedisDataAccessor;
import io.github.dimkich.integration.testing.redis.client.RedisPipeline;
import io.github.dimkich.integration.testing.redis.serde.RedisDataSchema;
import org.springframework.stereotype.Component;

@Component  // Wired automatically
public class BloomFilterAccessor implements RedisDataAccessor<CustomBloomFilter> {

    @Override
    public Class<CustomBloomFilter> getSupportedClass() {
        return CustomBloomFilter.class;
    }

    @Override
    public void store(byte[] key, CustomBloomFilter value,
                      RedisPipeline pipeline, RedisDataSchema schema) {
        pipeline.set(key, schema.getValueCodec().serialize(value));
    }
}
```

The accessor receives a `RedisPipeline`: commands are only queued and sent in batches. If a custom
type needs an arbitrary command, use `pipeline.execute("MYCOMMAND".getBytes(), args...)`. Do not try
to read a command result inside the accessor: replies are drained when a batch closes and at the end
of writing.

### Registering a `RedisValue` Subtype in Jackson

For the new type to be properly deserialized from XML, register it in
`TestSetupModule`:

```java
@Bean
TestSetupModule testSetupModule() {
    return new TestSetupModule()
            .addSubTypes(CustomBloomFilter.class);
}
```

The parent type `RedisValue` is already registered by the Redis module, so adding the subtype itself
is enough. After this, you can use `CustomBloomFilter` in XML tests by its short name.

Source Adapters (`TestSerdeAdapter`)
------------------------------------

Your application may already have complex Redis clients configured (e.g., proprietary
Jedis wrappers or third-party clients) that hold serialization rules internally. To avoid
duplicating their code in tests, write an **adapter** that converts a native single-slot source
(e.g., a Spring Data `RedisSerializer` or a Redisson `Codec`) into the serde contract — an
"object ↔ ByteBuffer" pair. The general adapter selection rules (class hierarchy traversal,
candidate order, `null` = "not mine") are described in
[Serde Extensibility](../serde/Extensibility.md#a-custom-adapter-testserdeadapter).

The adapter implements `TestSerdeAdapter<S, I, O, C, R, P>` and returns an `input -> output` converter
built via `TestSerdeConverter.of(...)`.

### Example: Adapter for a Custom Serializer

Suppose your application declares a custom serializer bean:

```java
public class CustomSerializer {
    public byte[] write(Object value) { ... }
    public Object read(byte[] data) { ... }
}
```

Implement a serialization adapter:

```java
package com.example.redis.adapter;

import com.example.CustomSerializer;
import io.github.dimkich.integration.testing.redis.serde.RedisComponentRole;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.serde.TestSerdeAdapter;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.Getter;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

@Component // The adapter is picked up by the adapter manager automatically
@Getter
public class CustomSerializerAdapter
        implements TestSerdeAdapter<CustomSerializer, Object, ByteBuffer, TestSerdeContext, RedisComponentRole,
        StandardSerdeProperties> {

    private final Class<CustomSerializer> sourceClass = CustomSerializer.class;

    private final Class<Object> inputClass = Object.class;

    private final Class<ByteBuffer> outputClass = ByteBuffer.class;

    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;
    private final Class<StandardSerdeProperties> propertiesClass = StandardSerdeProperties.class;

    @Override
    @Nullable
    public TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> adapt(
            CustomSerializer source, StandardSerdeProperties properties, Class<Object> inputClass,
            Class<ByteBuffer> outputClass, Class<TestSerdeContext> contextClass, RedisComponentRole role) {
        if (!ByteBuffer.class.equals(outputClass)) {
            return null;
        }
        return TestSerdeConverter.of(inputClass, outputClass, contextClass,
                (input, context) -> TestSerdeConverter.wrap(source.write(input)));
    }
}
```

The Redis slot role is `RedisComponentRole` (`VALUE`, `HASH_KEY`, `HASH_VALUE`); it is passed to
`adapt`. If the adapter is the same for all slots, the role may be ignored.

A symmetric `ByteBuffer -> Object` adapter calls `source.read(TestSerdeConverter.toByteArray(input))`.
After that, the serializer bean can be referenced from a schema component (`bean-ref`); the adapter is
wired automatically as an ordinary bean:

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          defaultSchema:
            value:
              bean-ref: "customSerializerBean"
```

### Redisson codec slots

When a schema component references a Redisson `Codec` (directly, via `RedissonClient`, or via another
bean with a `getCodec()` method), the core passes the slot role to the adapter, and the adapter
extracts the matching encoder/decoder pair: for `value` — `ValueEncoder`/`ValueDecoder`, for
`hash-key` — `MapKeyEncoder`/`MapKeyDecoder`, for `hash-value` — `MapValueEncoder`/`MapValueDecoder`.
That is why the same bean can be referenced from all three schema components, and hash fields are
serialized with their own codecs:

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          schemas:
            "cache:":
              value:
                bean-ref: "redissonClient"
              hash-key:
                bean-ref: "redissonClient"
              hash-value:
                bean-ref: "redissonClient"
```

Custom Binary Envelope Tags
-------------------------

Custom tags (`BinarySegmentProvider`/`BinarySegment`) are a shared capability of the serde core:
implement the segment and its provider and register the provider as a `@Component`. An example of
creating the `{XORMASK(mask)}` tag is described in
[Serde Extensibility](../serde/Extensibility.md#custom-binary-envelope-tags-binarysegmentprovider-binarysegment).

Custom Replication Command Handlers (`RedisSnapshotHandler`, `RedisStreamHandler`)
---------------------------------------------------------------------------------

If your application uses complex Redis commands or specific database modules (e.g.,
RedisJSON), such an event has nothing to apply it: the test fails with an
`UnsupportedOperationException` while waiting for replication synchronization (the error text
already hints at the required handler).

You can teach the replicator to handle these events by writing custom handlers.

### Custom Command Parser (`NamedCommandParser`)

If Redis executes a non-standard or new command not present in the `redis-replicator`
library, register a command parser for it:

```java
package com.example.redis.parser;

import io.github.dimkich.integration.testing.redis.replication.NamedCommandParser;
import org.springframework.stereotype.Component;

@Component // The replicator will automatically pick up this parser on startup
public class MyCustomCommandParser implements NamedCommandParser<MyCustomCommand> {

    @Override
    public String getCommandName() {
        return "MYCUSTOMCMD"; // Command name in uppercase
    }

    @Override
    public MyCustomCommand parse(Object[] command) {
        byte[] key = (byte[]) command[1];
        byte[] value = (byte[]) command[2];
        return new MyCustomCommand(key, value);
    }
}
```

Where `MyCustomCommand` is your command class extending `AbstractCommand`, with a constructor
`(byte[] key, byte[] value)` (for example, via Lombok `@AllArgsConstructor`).

### Live Stream Replication Handler (`RedisStreamHandler`)

Once the command is parsed, it must be applied to the local in-memory database mirror
(`RedisInMemoryStore`):

```java
package com.example.redis.handler;

import com.moilioncircle.redis.replicator.event.Event;
import io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore;
import io.github.dimkich.integration.testing.redis.replication.event.listener.RedisStreamHandler;
import com.example.parser.MyCustomCommand;
import org.springframework.stereotype.Component;

@Component // The event dispatcher will automatically register this handler
public class MyCustomCommandHandler implements RedisStreamHandler<MyCustomCommand> {

    @Override
    public boolean canHandle(Class<? extends Event> eventClass) {
        return MyCustomCommand.class.isAssignableFrom(eventClass);
    }

    @Override
    public void handle(MyCustomCommand event, RedisInMemoryStore store) {
        store.compute(event.getKey(), (schema, entry) -> entry.setValue(schema, event.getValue()));
    }
}
```

### RDB Snapshot Handler (`RedisSnapshotHandler`)

If a custom data type needs to be supported not only in the command stream but also loaded
during the initial full database snapshot (RDB), implement a snapshot event handler:

```java
package com.example.redis.handler;

import com.moilioncircle.redis.replicator.event.Event;
import com.moilioncircle.redis.replicator.rdb.datatype.KeyStringValueModule;
import com.moilioncircle.redis.replicator.rdb.datatype.Module;
import io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore;
import io.github.dimkich.integration.testing.redis.replication.event.listener.RedisSnapshotHandler;
import io.github.dimkich.integration.testing.redis.model.RedisHash;
import org.springframework.stereotype.Component;

@Component
public class MyModuleSnapshotHandler implements RedisSnapshotHandler<KeyStringValueModule> {

    @Override
    public boolean canHandle(Class<? extends Event> clazz) {
        return KeyStringValueModule.class.isAssignableFrom(clazz);
    }

    @Override
    public void handle(KeyStringValueModule event, RedisInMemoryStore store) {
        store.compute(event, RedisHash.class, (schema, hash) -> {
            Module module = event.getValue();
            // Your module unpacking logic and hash population...
            hash.putMapEntry("status", "LOADED_FROM_MODULE");
        });
    }
}
```

Custom snapshot handlers (`RedisSnapshotHandler`) and stream handlers (`RedisStreamHandler`) are
ordinary Spring beans: once registered, they are wired into replication event processing
automatically.

---
[← Back to Home](../README.md)
