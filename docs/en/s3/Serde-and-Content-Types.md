Serde and Content-Type in S3
============================

[Russian version](../../ru/s3/Serde-and-Content-Types.md)

The S3 object body format is chosen by Content-Type, the key extension or an explicit serde
setting; the `type` attribute in XML declares the Java value type, not the format. This page
describes the selection order, charset handling and source configuration.

How the Format Is Chosen
------------------------

1. **Explicit source in the configuration.** If `content` or a matching `keys` pattern sets `type`
   or `bean-ref`, it is used. Content-Type and the key extension no longer affect format selection.
2. **Structured Content-Type.** `application/json`, `application/xml`, `application/yaml` and
   their variants with the `+json`/`+xml`/`+yaml` suffixes.
3. **Key extension.** For example, `order.json` is read as JSON and `logo.png` as bytes.
4. **Binary Content-Type.** `application/octet-stream`, `application/pdf`, `image/*`, `font/*`,
   `application/vnd.*` and other binary types.
5. **Text or an unknown type.** `text/*` and everything else is read as `string`.

When no explicit source is set, Content-Type and the extension are checked in the order above. A
structured Content-Type beats the extension, and a recognized extension beats a binary
Content-Type. This lets an `order.json` uploaded as `application/octet-stream` be read as JSON.

### Structured Content-Types

| Content-Type                                                                   | Format |
|--------------------------------------------------------------------------------|--------|
| `application/json`, `text/json`, `*+json`                                      | `json` |
| `application/xml`, `text/xml`, `*+xml`                                         | `xml`  |
| `application/yaml`, `application/x-yaml`, `text/yaml`, `text/x-yaml`, `*+yaml` | `yaml` |

Content-Type parameters (for example, `charset=UTF-8`) are ignored for format selection. The
`charset` is handled separately — only for the string format.

### Key extensions

| Extensions                                                                                                                                          | Format                              |
|-----------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------|
| `json`, `xml`, `yaml`, `yml`                                                                                                                        | the corresponding structured format |
| `bin`, `png`, `jpg`, `jpeg`, `gif`, `bmp`, `webp`, `ico`, `tif`, `tiff`, `pdf`, `zip`, `gz`, `tar`, `7z`, `rar`, `jar`, `class`, `exe`, `dll`, `so` | `bytes`                             |

The extension is taken after the last dot of the key and compared case-insensitively. If there is
no dot or the key ends with a dot, no extension is resolved.

### Binary Content-Types

The following are read as `bytes`:

* `application/octet-stream`, `binary/octet-stream`;
* `application/pdf`, `application/zip`, `application/gzip`, `application/x-gzip`,
  `application/x-tar`, `application/x-7z-compressed`, `application/x-rar-compressed`,
  `application/x-bzip2`, `application/x-xz`;
* `application/wasm`, `application/x-protobuf`, `application/x-msgpack`, `application/cbor`;
* the `image/`, `audio/`, `video/`, `font/`, `application/vnd.` prefixes.

Types with the `+json`, `+xml` or `+yaml` suffix are handled as structured even if they start with
one of these prefixes.

### Selection examples

| Content-Type               | Key                 | Format   |
|----------------------------|---------------------|----------|
| `application/json`         | `logo.png`          | `json`   |
| `application/octet-stream` | `orders/order.json` | `json`   |
| `application/pdf`          | `reports/raw`       | `bytes`  |
| `image/png`                | `images/logo`       | `bytes`  |
| `text/csv`                 | `data`              | `string` |
| `application/x-unknown`    | `data`              | `string` |
| not set                    | `orders/order.json` | `json`   |
| not set                    | `notes/readme.txt`  | `string` |

For an object written by the application without Content-Type, S3 usually substitutes
`application/octet-stream`. Such an object without a recognized extension is read as `bytes`, not
as a string. This is the most common reason for an unexpected `type="byte[]"` in a diff.

Charset
-------

Charset applies only to the `string` format. If Content-Type declares a charset other than the
default (UTF-8 and US-ASCII), text is encoded and decoded in that charset:

```xml
<object key="legacy/message.txt">
    <content contentType="text/plain; charset=windows-1251">Привет</content>
</object>
```

Content-Type parsing rules:

* parameters after `;` are supported, for example `text/plain; foo=bar; charset=windows-1251`;
* the charset value may be quoted: `charset="windows-1251"`;
* an empty charset (`charset=""`) means UTF-8;
* UTF-8 and US-ASCII do not change the default encoding (UTF-8);
* an unknown encoding fails with an error that names the charset and Content-Type.

Charset affects both seeding and reading:

* when uploading, text is encoded in the declared charset;
* when reading, bytes are decoded with the same charset;
* on upload, raw bytes (`type="byte[]"`) pass through without re-encoding even when a charset is
  declared.

Charset is used only when the effective format is `string`. If `type: json`, `xml`, `yaml`,
`bytes`, `bean-ref` or an FQCN is configured, the Content-Type charset is ignored. An explicit
`type: string` uses the charset.

`binary-envelope` wraps the string codec, so it also works for non-UTF-8 text: the text is encoded
in the required charset and then wrapped in the envelope.

Serde Configuration
-------------------

Serde is configured at three levels:

* globally — `integration.testing.s3.content`;
* per connection — `connections.<name>.content`;
* per key pattern — `keys.<prefix>.*`.

| Property            | What it does                                                                       |
|---------------------|------------------------------------------------------------------------------------|
| `type`              | Provider name (`string`, `json`, `xml`, `yaml`, `bytes`, ...) or FQCN              |
| `bean-ref`          | Name of a ready-made Spring bean of the source                                     |
| `target-class`      | Value class for Jackson providers                                                  |
| `object-mapper-ref` | Mapper bean name (`ObjectMapper`, `XmlMapper`, `YAMLMapper`) for Jackson providers |
| `binary-envelope`   | Binary envelope template around the source                                         |

`type` without a dot is a registered provider name. `type` with a dot is a fully qualified source
class name, including a `SerdeCodec` implementation. `bean-ref` and `type` are mutually exclusive
at one level.

`target-class` and `object-mapper-ref` work only with a provider — explicit (`type`) or selected by
Content-Type/extension. They are not applied to `bean-ref` or an FQCN: such a configuration is
rejected at startup. `binary-envelope` is the exception: it wraps any source.

When no source is set, the format is resolved by Content-Type and key as described above. If
nothing is recognized, `string` is used.

A codec configured by FQCN is instantiated once per direction. Such a codec must be stateless; use
`bean-ref` for a stateful codec. S3 calls the codec with the standard `TestSerdeContext`: declare
the codec as `SerdeCodec<Object, TestSerdeContext>`. A codec with its own context type is not
supported in S3. See [Extensibility](Extensibility.md) for details.

Examples
--------

### JSON by Content-Type

If the object already has `application/json`, no extra configuration is needed:

```xml
<object key="orders/order-1.json">
    <content contentType="application/json" type="LinkedHashMap">
        <id>order-1</id>
        <customer>Anton</customer>
    </content>
</object>
```

### JSON with a type and a custom ObjectMapper

```yaml
keys:
  "[documents/orders/]":
    type: json
    target-class: com.example.Order
    object-mapper-ref: camelCaseObjectMapper
```

`target-class` sets the class into which the value is deserialized; it does not affect
serialization. `object-mapper-ref` selects a specific mapper; without it, the single matching bean
or the standard mapper is used.

### Binary objects

```yaml
keys:
  "[documents/images/]":
    type: bytes
```

Such values are written in XML as `type="byte[]"` in Base64.

### Binary envelope

```yaml
keys:
  "[documents/envelope/]":
    type: json
    binary-envelope: '{VER(1)}{LEN(INT, BE)}{CONTENT}'
```

The template and available tags are described in
[Binary Envelopes](../serde/Binary-Envelopes.md).

### Text in an explicit encoding

```yaml
keys:
  "[documents/legacy/]":
    type: string
```

The object Content-Type then provides the charset:

```xml
<insert key="documents/legacy/message.txt"
        contentType="text/plain; charset=windows-1251">Привет</insert>
```

Diagnostics
-----------

| Error                                                        | Cause and solution                                                                                                                             |
|--------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------|
| `Unknown serde provider [x] ...`                             | No provider with that name for this configuration (or it is available only with another one). Check `type` and the provider list in the error. |
| `Both 'beanRef' and 'type' are set on the same serde config` | Leave only one source.                                                                                                                         |
| `Field 'targetClass'/'objectMapperRef' has no effect ...`    | These fields cannot be combined with `bean-ref` or FQCN.                                                                                       |
| `Unsupported charset '...' in content type '...'`            | Use an existing encoding or remove the charset parameter.                                                                                      |
| `No converter for [...]`                                     | The source did not create a converter for one of the directions (read or write). Check `type`/`bean-ref`.                                      |

Common serde errors and settings inheritance are described in the
[Serde overview](../serde/README.md).

---
[← Back to Main](../README.md)
