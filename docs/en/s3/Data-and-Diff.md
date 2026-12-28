Data Preparation and S3 Snapshots
=================================

[Russian version](../../ru/s3/Data-and-Diff.md)

Testing S3 logic consists of two steps:

1. **Writing the Initial State (Seed).** Use `<init type="S3StorageInit">` to declare the buckets
   and objects that must exist in S3 before the test.
2. **Verifying Changes (Assert).** Use `<diff>` to describe which objects and buckets must appear,
   change or disappear after the application runs.

S3 has no separate data types like Redis: there are objects with a body and Content-Type, and
there are buckets. All value handling is described on this page and in
[Serde and Content Types](Serde-and-Content-Types.md).

Initialization with `<init>`
----------------------------

```xml
<init type="S3StorageInit" name="s3">
    <bucket name="documents">
        <object key="orders/order-1.json">
            <content contentType="application/json" type="LinkedHashMap">
                <id>order-1</id>
                <customer>Anton</customer>
                <status>NEW</status>
            </content>
        </object>
    </bucket>
</init>
```

* `name` is the connection name from `integration.testing.s3.connections`. When omitted, `s3` is
  used.
* `<bucket>` is a group of objects in one bucket. The name is declared once, and objects inside
  carry only their `key`.
* `<object key="...">` is one object. The key is required and must not be empty.
* `<content>` is the object body. When the element is absent, the object is uploaded empty.

### Buckets

`<bucket name="documents">` declares a bucket and its contents. A bucket without objects declares
an empty bucket:

```xml
<bucket name="empty-bucket"/>
```

When the bucket name is omitted or empty, the default bucket is used: the connection
`default-bucket`, then the first bucket from `buckets`. In auto-discovery mode without
`default-bucket`, the bucket must be set explicitly.

### Object body forms

**Plain text.** Without a `type` attribute, the content is treated as a string:

```xml
<object key="notes/hello.txt">
    <content>hello</content>
</object>
```

**Structured value.** The `type` attribute declares the content type. For JSON, XML and YAML,
`LinkedHashMap` or a custom POJO registered in `TestSetupModule` is convenient:

```xml
<object key="orders/order-1.json">
    <content contentType="application/json" type="LinkedHashMap">
        <id>order-1</id>
        <customer>Anton</customer>
    </content>
</object>
```

**Classpath file.** The `file` attribute reads raw bytes, so JSON, XML and binary fixtures do not
need escaping inside the test XML:

```xml
<object key="orders/order-2.json">
    <content contentType="application/json" file="fixtures/order.json"/>
</object>
```

**Binary data.** Bytes are written in Base64 with `type="byte[]"`:

```xml
<object key="images/logo.png">
    <content contentType="image/png" type="byte[]">iVBORw0KGgo=</content>
</object>
```

**Empty body.** An object without `<content>` is uploaded with an empty body:

```xml
<object key="flags/empty.txt"/>
```

### Content-Type during initialization

The Content-Type of a seed object is resolved as follows:

1. the explicit `contentType` attribute;
2. the type implied by the key extension (`.json`, `.png`, `.pdf`, ...);
3. `text/plain` when nothing is recognized.

This matters: a seed without Content-Type and without a known extension is a string
(`text/plain`), while an object written by the application without Content-Type is usually returned
by S3 as `application/octet-stream`, and without a recognized key extension the framework reads it
as `bytes`. If JSON is expected, set Content-Type explicitly or use a key with the `.json` extension.

### Declaration lifecycle

`S3StorageInit` declarations accumulate down the test hierarchy:

* a container `init` applies to all nested cases;
* a case `init` is added to the container declaration; an object with the same `bucket/key`
  overrides the previously declared one;
* a case without its own `init` keeps the container declaration;
* an empty `<init type="S3StorageInit" name="s3"/>` resets the accumulated declaration of that
  connection — on a full apply the managed buckets become empty;
* an `init` inside `<test type="Part">` only adds and updates the declared objects and buckets and
  never deletes anything. An empty `init` inside a part clears nothing.

A full apply (container, case) makes the declaration authoritative:

* declared buckets are created;
* declared objects are created or updated;
* objects that are not declared are deleted from the managed buckets;
* in auto-discovery mode, buckets that are not declared are removed as well;
* with an explicit `buckets` list, configured buckets are not removed, but if the SUT deletes one,
  the next `init` restores it.

When neither a container nor a case declares S3 init, no initialization runs and the managed buckets
keep their content. When a declaration exists, it is applied again before every case, so objects left
by the previous case do not affect the next one.

If the file declares several connections, each is cleared and restored independently: an empty
`init` of one connection does not touch another.

Verifying Changes with `<diff>`
-------------------------------

`<diff>` is built by comparing the state before and after the test. S3 has two record kinds:

* an object — key `bucket/key`;
* a bucket — key `bucket:<name>` with `type="bucket"`.

The operation is set by the element tag:

* `insert` — the record did not exist and appeared after the test;
* `update` — the record existed and changed;
* `delete` — the record existed and disappeared.

A `delete` element omits the body, but `type` is written when the value has an explicit type (for
example, `LinkedHashMap` or `byte[]`).

For an object, the body is its deserialized content. The `contentType` attribute describes the
Content-Type after the test (when the server reports it). Size and ETag are not written to
expectations: they are technical metadata used to decide whether the body must be read again.

### Examples

A new JSON object:

```xml
<diff storage="s3">
    <insert key="documents/orders/order-2.json" type="LinkedHashMap"
            contentType="application/json">
        <id>order-2</id>
        <customer>Petr</customer>
        <status>NEW</status>
    </insert>
</diff>
```

Changing one field. The body of `update` may contain only the changed fields:

```xml
<diff storage="s3">
    <update key="documents/orders/order-1.json" type="LinkedHashMap"
            contentType="application/json">
        <status>DONE</status>
    </update>
</diff>
```

Deleting an object:

```xml
<diff storage="s3">
    <delete key="documents/orders/order-1.json" type="LinkedHashMap"/>
</diff>
```

Deleting a bucket. S3 deletes only an empty bucket. If the bucket disappeared, its objects were
removed earlier; the diff contains both the object deletions and the bucket deletion:

```xml
<diff storage="s3">
    <delete key="bucket:archive" type="bucket"/>
    <delete key="archive/report.pdf" type="byte[]"/>
</diff>
```

A new empty bucket:

```xml
<diff storage="s3">
    <insert key="bucket:new-bucket" type="bucket"/>
</diff>
```

### Content-Type-only changes

If only the Content-Type of an object changed, the diff shows the object as `update` with the new
`contentType` attribute; the body may stay the same.

Content-Type is part of the object snapshot. The module requests object metadata in the same listing
request, and MinIO returns Content-Type right away. If the server does not report Content-Type in
listings, a metadata-only change with the same size and ETag may be invisible until the body is read.

### Excluding fields

Fields listed in `excluded-fields` are removed from the read value before comparison. The object
itself is not changed in S3: the full value is stored, but the diff does not see differences in the
excluded fields.

```yaml
excluded-fields:
  - customer.email
```

Fields are unioned across levels: global + connection + key pattern. See
[Configuration](Configuration.md) for details.

### When the diff is empty

An empty diff is a normal result when:

* the application did not change the managed buckets;
* the change happened in an unmanaged bucket (not listed in `buckets`);
* only an excluded field changed;
* only Content-Type changed, and the server does not report it in listings (size and ETag are the
  same).

If the change should have been visible, check Content-Type, the key extension and the key pattern
settings — see [Troubleshooting](Troubleshooting.md).

---
[← Back to Main](../README.md)
