Troubleshooting S3 Tests
========================

[Russian version](../../ru/s3/Troubleshooting.md)

This section collects typical S3 configuration errors, bucket issues, empty diffs and unexpected
content formats.

The S3 Container Does Not Start
-------------------------------

### Symptoms

The context fails at startup:

```
S3 container for connection 'documents' failed to start with image ...
```

or

```
S3 container type 'generic' requires the container.docker-image property
```

### Cause and solution

1. **Docker is not running or is unavailable.** Check Docker and the permissions of the current
   user.
2. **The image cannot be pulled.** Check registry access and the `docker-image` name.
3. **The `generic` preset has no image.** For `container.type: generic`, set
   `container.docker-image` explicitly.
4. **The image starts slowly.** Increase `wait-timeout-in-seconds` or configure a readiness check.
5. **Readiness checks conflict.** Do not set `wait-log-message` and `wait-http-path` together; the
   module fails with `S3 container cannot use both wait-log-message and wait-http-path`.
6. **The test is not annotated with `@EnableTestS3`.** Containers are started only for annotated
   tests; declaring the connection in `application-test.yml` is not enough.

For a custom image without a built-in readiness check, configure `wait-http-path` or
`wait-log-message`; otherwise the container may be considered ready too early.

Settings Are Invisible: `S3 connection '...' is not visible in the local configuration used by the probe`
---------------------------------------------------------------------------------------------------------

### Cause

S3 connections are read by the pre-Spring probe only from the local configuration. If the
connection settings exist only in a remote source (Vault, Config Server) or in a source the probe
does not read (`@PropertySource` and `@DynamicPropertySource` on application configuration
classes), no container starts and the startup fails; for a connection from a remote source the
error is `S3 connection '<name>' is not visible in the local configuration used by the probe`. If
the connection is not declared at all (for example, its file is in an inactive profile), the
storage is not created and `<init>` for such a connection fails with
`TestDataStorage '<name>' not found`.

### Solution

Move the `integration.testing.s3` block to the local configuration (`application.yml`,
`application-<profile>.yml`, a local `spring.config.import`, `@SpringBootTest(properties)`) and
enable the profile with `@ActiveProfiles("test")`. The connection name in YAML,
`<init name="...">` and the `storage` attribute of `<diff>` must match case-sensitively; a valid
name matches `[A-Za-z][A-Za-z0-9_-]*`.

External Endpoint: No host or Credentials
-----------------------------------------

### Symptoms

```
S3 connection 'external' has no host: set integration.testing.s3.connections.external.host
or declare a container
```

```
S3 connection 'external' has no credentials: set
integration.testing.s3.connections.external.access-key and .secret-key
```

### Solution

For an external connection, set `host`, `access-key` and `secret-key`. If the `container` block is
present, disable the container with `container.enabled: false`: the block takes precedence over
`host`. `port` defaults to `9000`; for TLS use `secure: true` and the corresponding port.

If the `container` block is absent, a connection without `host` is treated as embedded and tries to
start MinIO, while a configured `host` without a `container` block makes the connection external.
If the `container` block is present, disable the container explicitly for an external S3.

Bucket Is Not Allowed
---------------------

### Symptoms

```
S3 connection 'documents': bucket 'other' is not declared in the connection bucket list
[documents, archive]
```

### Cause

The connection has an explicit `buckets` list, and `<init>` or an object references a bucket
outside that list.

### Solution

Add the bucket to `buckets` or fix the name in `<init>`/`default-bucket`. With an explicit list,
the module neither creates nor reads buckets outside it.

Auto-Discovery Deleted Data
---------------------------

### Symptoms

After a test, objects or entire buckets that were not declared in `<init>` disappeared.

### Cause

`buckets` is not set or is empty, so the module manages **all** buckets visible to the credentials.
A full `init` deletes undeclared objects and buckets. The module logs a warning about this.

### Solution

Always set `buckets` explicitly in a shared environment. Use auto-discovery only on an isolated
stand where no other data exists.

`<diff>` Is Empty Although the Application Wrote to S3
------------------------------------------------------

### Cause 1: the bucket is not managed

With an explicit `buckets` list, changes in a bucket outside the list are invisible. Check that the
bucket belongs to the connection `buckets`.

### Cause 2: only an excluded field changed

Fields from `excluded-fields` are removed from the value before comparison. Check global settings,
connection settings and `keys` patterns.

### Cause 3: only Content-Type changed

If the server does not report Content-Type in listings and the size and ETag did not change, a
metadata-only change may be invisible until the body is read. MinIO reports Content-Type in
listings.

### Cause 4: nothing actually changed

Check that the SUT wrote to the same endpoint and bucket that the framework reads. The
application's client may point to a different S3.

JSON Was Expected, but a String or `byte[]` Was Returned
--------------------------------------------------------

### Cause 1: the SUT did not set Content-Type

If the application writes an object without Content-Type, S3 usually substitutes
`application/octet-stream`. An object without a recognized extension is read as `bytes`. Set
Content-Type when uploading or use a key with the `.json`, `.xml` or `.yaml` extension.

### Cause 2: the seed has no type or extension

A seed object without Content-Type and without a known extension gets `text/plain` and is read as a
string. If it must be JSON, set `contentType="application/json"` or use a `*.json` key.

### Cause 3: an explicit `type` overrides Content-Type

If `content` or a pattern sets `type: string`, Content-Type `application/json` no longer selects
JSON. Remove the explicit source or set the correct `type`.

### Cause 4: the extension is not recognized

The supported extensions and Content-Types are listed in
[Serde and Content Types](Serde-and-Content-Types.md).

Charset Error
-------------

### Symptoms

```
Unsupported charset 'utf-9' in content type 'text/plain; charset=utf-9'
```

### Solution

Use an existing encoding. An empty charset (`charset=""`) means UTF-8. Quotes around the value are
allowed. Charset applies only to the `string` format; it is ignored for `json`, `xml`, `yaml`,
`bytes`, `bean-ref` and FQCN.

If the text looks garbled, check that the Content-Type charset matches the encoding in which the
application actually wrote the bytes. For raw bytes (`type="byte[]"`), charset does not re-encode
the data.

Prefetch Is Disabled
--------------------

### Symptoms

A log message says that prefetch is disabled or unsupported.

### Cause

Prefetch works only with MinIO. It is enabled by default for an embedded MinIO, only enabled with
`prefetch: true` for an external endpoint, and never enabled for LocalStack, SeaweedFS, S3Mock or
`generic`.

### Solution

Nothing needs to be done: prefetch is an optimization, not a correctness requirement. The diff
still downloads changed bodies through the regular listing. Enable it only for an external MinIO
when large tests need faster access.

`NoSuchBucket` During Clearing or Listing
-----------------------------------------

A missing bucket is not an error: the module treats it as empty. The next `init` restores a
configured bucket and its objects. If the bucket should not have disappeared, check the application
code and the `S3StorageInit` declaration; in auto-discovery mode the bucket may have been removed
as undeclared.

The Test Became Slow
--------------------

For every case, the module performs a recursive listing of the managed buckets. Bodies are
downloaded only for new and changed objects; prefetch may warm them in advance. If a test is slow:

* limit `buckets` to an explicit list;
* do not keep large objects that are not involved in verification in managed buckets;
* disable prefetch if it does not help;
* remember that `excluded-fields` does not avoid downloading the body — the field is excluded only
  from the comparison.

---
[← Back to Main](../README.md)
