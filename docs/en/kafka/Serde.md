Serialization and Deserialization (Serde)
=========================================

[Russian version](../../ru/kafka/Serde.md)

Why it is needed
----------------

The framework exchanges raw bytes with the broker: an `<inboundMessage>` must be serialized before it is
sent, and captured application messages must be deserialized to be shown in the Diff. The
`serializer`/`deserializer` topic settings control how this is done. The application's own clients are
not replaced — the application keeps using its own serializer.

Default setup
-------------

If nothing is configured for a topic, strings are used:

* `key` — string (UTF-8);
* `value` — string (UTF-8);
* `headers` — plain headers "as is".

This is enough for a quick start and text messages.

Two configuration styles
------------------------

**Record base.** The record-level fields `type`, `bean-ref`, `target-class`, `object-mapper-ref`,
`properties` and the `spring-json`/`spring-xml` settings are a base for all parts: when the
configuration is loaded they are merged into the `value`, `key` and `headers` components, and a value
configured in a component overrides the base. When the base does not define a format, the parts use
the defaults: `key` and `value` are strings, `headers` are plain.

```yaml
"order-out":
  deserializer:
    type: json
    target-class: com.example.kafka.OrderEvent
    key:
      type: string
```

**Per part.** Key, value and headers are configured separately; parts override the base field by
field:

```yaml
"order-out":
  deserializer:
    type: json
    key:
      type: string
    value:
      target-class: com.example.kafka.OrderEvent
    headers:
      type: org.springframework.kafka.support.DefaultKafkaHeaderMapper
```

The base fields are inherited by every part; if a part's source is an FQCN or `bean-ref`, do not leave
`target-class`/`object-mapper-ref` in the base — set them on the part that needs them.

Components may also be configured explicitly — the base fills their undefined fields:
for example, `value: {binary-envelope: ...}` works together with the record-level `type: json`.

Provider reference
------------------

The providers shared by all platforms (`string`, `json`, `xml`, `yaml`, `bytes`), the
`target-class`/`object-mapper-ref` fields and the source selection rules are described in the
[Serde overview](../serde/README.md). In Kafka the providers below are available both as a whole
record and as parts; the table lists their roles:

| `type`                                   | Available at     | What it does                                                                                                        |
|------------------------------------------|------------------|---------------------------------------------------------------------------------------------------------------------|
| `string`, `json`, `xml`, `yaml`, `bytes` | record and parts | core formats — see the [Serde overview](../serde/README.md)                                                         |
| `spring-json`                            | record and parts | Spring Kafka `JsonSerializer`/`JsonDeserializer` with type info in headers; in `headers` — the Spring header mapper |
| `spring-xml`                             | record and parts | the same for XML                                                                                                    |
| fully qualified class name               | record and parts | the class is created and used as is                                                                                 |
| `bean-ref`                               | record and parts | a ready Spring bean is used as is                                                                                   |

At the record level, `type`/`bean-ref` may also point to a native Kafka `Serializer`/`Deserializer`
or `Serde` (for `Serde` its `serializer()` and `deserializer()` are used): after the merge it becomes
the serde of every part, unless the part is overridden by its own configuration.

`spring-json`/`spring-xml` can be applied to individual parts as well: in `key`/`value` they work as
`JsonSerializer`/`JsonDeserializer` (`__Key_TypeId__` for the key, `__TypeId__` for the value), and in
`headers` as the Spring header mapper.

If the base is not set and only `value` is configured, the `key` stays a string and `headers` stay
plain.

`binary-envelope` — a binary envelope template (see [Binary Envelopes](../serde/Binary-Envelopes.md)) —
can be added only to the `key`/`value` parts: any source of a part works — a core provider
(`json`/`xml`/…), `spring-json`/`spring-xml` or a native Kafka `Serializer`/`Deserializer` (FQCN `type`
or `bean-ref`). A whole-record `binary-envelope` is not
supported: to wrap the value, configure the envelope on `value` (for example,
`value: {binary-envelope: ...}` together with the record-level `type: json`). `binary-envelope`
is not supported for `headers`: headers are serialized per value.

Passing parameters to a native serializer (`properties`)
--------------------------------------------------------

For a source configured by a fully qualified class name in `type`, parameters can be passed to
`configure`:

```yaml
integration:
  testing:
    kafka:
      connections:
        platform:
          serializer:
            type: com.example.serde.CustomSerializer
            properties:
              custom.format: JSON
              custom.types: com.example.Letter
```

`properties` can be set in the `serializer`/`deserializer` blocks at any level — globally, on a
connection, topic or in a part (`key`/`value`/`headers`). Maps are inherited and merged by key, a child
value wins; `deserializer` is configured separately. Keys containing dots are passed to `configure` as
is.

The parameters apply only to an FQCN source (`type` with a dot): `Serializer`/`Deserializer` receive
`configure(Map, boolean)`, `Serde` receives its `configure`, `Configurable` or a source with a
single-argument `configure(Map)` receives the matching call. `isKey` is `true` for `key` and `false`
for `value`/`headers`. A `bean-ref` source is not reconfigured — the bean belongs to the application
and is already configured by it. Named providers (`spring-json`/`spring-xml`, etc.) use their own
settings.

The `spring-json` and `spring-xml` settings
-------------------------------------------

The mapper is selected from `object-mapper-ref`, otherwise from the single `ObjectMapper`
(`spring-json`) or `XmlMapper` (`spring-xml`) bean. When there is no such bean, a standard mapper
is created lazily: Spring Kafka's default mapper for JSON and a standard `XmlMapper` for XML.

These providers write the class name into Kafka headers, which allows deserializing polymorphic data:

| Field                   | Applies to      | Description                                                                                                     |
|-------------------------|-----------------|-----------------------------------------------------------------------------------------------------------------|
| `add-type-info-headers` | serialization   | add the class name to headers (`true`/`false`); Spring adds it by default                                       |
| `use-type-info-headers` | deserialization | read the class name from headers                                                                                |
| `trusted-packages`      | deserialization | packages allowed for type resolution; Spring trusts only `java.util` and `java.lang` by default; `*` allows all |
| `target-class`          | deserialization | class to deserialize the value into — see the note below                                                        |

The `target-class` of `spring-json`/`spring-xml` sets the class to deserialize the value into. When it
is set for `value`, the type header is not read — the value is always deserialized into that class. To
let the type header take precedence and use `target-class` as a fallback, also set
`use-type-info-headers: true`.

Example of a polymorphic pair:

```yaml
"order-events":
  serializer:
    type: spring-json
    add-type-info-headers: true
  deserializer:
    type: spring-json
    use-type-info-headers: true
    trusted-packages: "*"
```

In `<inboundMessage>` you can specify the value type right in the XML, and the framework will serialize
it as an object:

```xml

<inboundMessage type="KafkaRecord" connection="kafka1" topic="order-events">
    <key>order-1</key>
    <value type="OrderEventDto">
        <orderId>order-1</orderId>
        <status>PROCESSED</status>
    </value>
</inboundMessage>
```

The `spring-json`/`spring-xml` serializer adds the `__TypeId__` header itself, and removes it from the
captured record when reading — so it will not be present in the `<outboundMessage>` expectation of the
main connection (it is visible only on the monitor connection).

Header serialization
--------------------

Headers can be described in two ways:

* **plain format (the default when the base does not define a header format)** — each value is
  written as a string; repeated values are preserved in order of appearance. Suitable for simple
  text headers.
* **`DefaultKafkaHeaderMapper`** — a Spring mapper: it encodes values with their types and adds the
  service header `spring_json_header_types`, which it uses to restore their types when reading. The
  `__TypeId__` header is not handled specially and is passed through as an ordinary one (in XML —
  `type="byte[]"`). It is specified explicitly:

```yaml
headers:
  type: org.springframework.kafka.support.DefaultKafkaHeaderMapper
```

Only context-free serializers are allowed for headers (strings, JSON, XML, YAML, bytes, native classes).
`spring-json`/`spring-xml` in headers produce the Spring header mapper; `binary-envelope` is not
supported for headers.

Configuration examples
----------------------

```yaml
topics:
  # Default strings — no configuration needed
  "text-in": { }

  # Whole record via JSON
  "json-in":
    serializer:
      type: json
  "json-out":
    deserializer:
      type: json
      target-class: com.example.kafka.JsonDto

  # Per part: string key, JSON value, Spring mapper for headers
  "json-parts-in":
    serializer:
      key:
        type: string
      value:
        type: json
      headers:
        type: org.springframework.kafka.support.DefaultKafkaHeaderMapper

  # Bytes
  "byte-in":
    serializer:
      type: bytes

  # Native Kafka classes
  "text-native-in":
    serializer:
      key:
        type: org.apache.kafka.common.serialization.StringSerializer
      value:
        type: org.apache.kafka.common.serialization.StringSerializer

  # A ready serializer bean
  "custom-in":
    serializer:
      bean-ref: myCustomRecordSerializer

  # A ready Serde bean
  "serde-in":
    serializer:
      bean-ref: customSerde

  # FQCN with configure parameters
  "configured-in":
    serializer:
      type: com.example.serde.CustomSerializer
      properties:
        custom.format: JSON
```

If you need a custom format
---------------------------

If no provider fits, you can write your own serializer, deserializer or format provider — see
[Extensibility](Extensibility.md).

---
[← Back to Home](../README.md)
