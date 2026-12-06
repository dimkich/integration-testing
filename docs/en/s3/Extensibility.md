S3 Extensibility
================

[Russian version](../../ru/s3/Extensibility.md)

S3 uses the framework's shared serde pipeline. To support a non-standard body format, implement the
public `SerdeCodec` interface or register a core serde provider/adapter. No S3 module configuration
changes or custom storage are required.

Custom `SerdeCodec`
-------------------

`SerdeCodec<V, C extends TestSerdeContext>` describes a bidirectional conversion between a Java
value and bytes:

```java
package com.example.s3;

import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

public final class HexSerdeCodec implements SerdeCodec<Object, TestSerdeContext> {

    private static final HexFormat HEX = HexFormat.of();

    @Override
    public Object deserialize(byte[] data, TestSerdeContext context) {
        if (data == null) {
            return null;
        }
        String hex = new String(data, StandardCharsets.US_ASCII);
        return new String(HEX.parseHex(hex), StandardCharsets.UTF_8);
    }

    @Override
    public byte[] serialize(Object object, TestSerdeContext context) {
        if (object == null) {
            return null;
        }
        String hex = HEX.formatHex(String.valueOf(object).getBytes(StandardCharsets.UTF_8));
        return hex.getBytes(StandardCharsets.US_ASCII);
    }
}
```

A codec must:

* handle `null`;
* not mutate the input array;
* be safe for concurrent use;
* be stateless when configured by FQCN.

### Configuring through `type`

```yaml
keys:
  "[documents/hex/]":
    type: com.example.s3.HexSerdeCodec
```

`type` with a dot is a fully qualified class name. Spring creates the codec itself. Such a codec
is instantiated once per direction (serialization and deserialization), so it must not hold state.

### Configuring through `bean-ref`

If the codec needs state, configuration or dependencies, declare it as a Spring bean:

```java
@Bean
SerdeCodec<Object, TestSerdeContext> prefixSerdeCodec(MyPrefixSettings settings) {
    return new MyStatefulCodec(settings.prefix());
}
```

```yaml
keys:
  "[documents/bean/]":
    bean-ref: prefixSerdeCodec
```

`bean-ref` returns a ready-made bean as is; `target-class` and `object-mapper-ref` are not applied
to it. `binary-envelope` works with `bean-ref` as well.

### Context and binary envelopes

S3 calls the codec with the standard `TestSerdeContext`. If your codec declares a custom context,
it must explicitly support the context-free methods `serialize(Object)` and `deserialize(byte[])`;
otherwise a call from S3 fails.

`binary-envelope` is applied by the core serde layer around the ready codec. No custom packing code
is needed:

```yaml
keys:
  "[documents/hex-envelope/]":
    type: com.example.s3.HexSerdeCodec
    binary-envelope: '{VER(1)}{LEN(INT, BE)}{CONTENT}'
```

Other Serde Extension Points
----------------------------

S3 adds no format factories of its own: the common core extension points are used.

| Extension point             | When it is needed                                                     |
|-----------------------------|-----------------------------------------------------------------------|
| `TestSerdeProviderFactory`  | A named format configured in `type` without a dot                     |
| `TestSerdeConverterFactory` | A converter selected by the configuration class rather than by a name |
| `TestSerdeAdapter`          | A ready native application serializer that must be bridged to serde   |
| `TestSerdeDecoratorFactory` | A shared wrapper around a converter                                   |
| `BinarySegmentProvider`     | A custom tag in a `binary-envelope` template                          |

They are all registered as regular Spring beans (`@Component` or `@Bean`) and described in
[Serde Extensibility](../serde/Extensibility.md).

For example, a custom named format can be used in a key pattern:

```yaml
keys:
  "[documents/custom/]":
    type: my-format
```

The provider named `my-format` must be a Spring bean. A complete factory example is available in
[Serde Extensibility](../serde/Extensibility.md).

Custom Types for Inline Content
-------------------------------

To write a custom class in `<content type="Order">`, register it in `TestSetupModule`:

```java
@Bean
TestSetupModule testSetupModule() {
    return new TestSetupModule()
            .addSubTypes(Order.class, "Order");
}
```

The object can then be declared in XML:

```xml
<object key="orders/order-1.json">
    <content contentType="application/json" type="Order">
        <id>order-1</id>
        <customer>Anton</customer>
    </content>
</object>
```

Type registration, aliases and cloning are described in detail in
[TestSetupModule Configuration](../TestSetupModule.md).

What S3 Does Not Have
---------------------

Unlike the Redis module, S3 has no user extension points for data access, replication handlers or
push messages. The built-in snapshot storage reads the state, and prefetch is an internal MinIO
optimization rather than an extension API. A fundamentally different way of reading S3 would be a
separate module, not an S3 module setting.

---
[← Back to Main](../README.md)
