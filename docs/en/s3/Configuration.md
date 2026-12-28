S3 Module Configuration: Parameter Reference
=============================================

[Russian version](../../ru/s3/Configuration.md)

All S3 testing settings are declared in Spring Boot configuration files under the
`integration.testing.s3` prefix.

S3 connections are read by the pre-Spring probe: that is where the module decides whether to start
a container and where to connect. Put the whole `integration.testing.s3` block in the local
configuration: `application.yml`, `application-<profile>.yml`, `@SpringBootTest(properties)` or
`@TestPropertySource`. When using the `test` profile, enable it with `@ActiveProfiles("test")`.
Containers are started only for tests annotated with `@EnableTestS3` (including through a
meta-annotation); the configuration alone does not activate them.

Connections
-----------

Keys in the `connections` section are **logical connection names**. They are used in:

* `<init type="S3StorageInit" name="...">`;
* the `storage` attribute of `<diff>`;
* module bean names: `<name>S3Client`, `<name>TestDataStorage`, and so on.

There is no bean with the bare connection name. The name does not have to match the application's
S3 client bean: the framework opens its own connection anyway. Valid names match
`[A-Za-z][A-Za-z0-9_-]*`.

If the application works with several S3 instances, declare several connections:

```yaml
integration:
  testing:
    s3:
      connections:
        documents:
          container:
            type: minio
          access-key: testAccessKey
          secret-key: testSecretKey
          buckets:
            - documents
            - archive
          default-bucket: documents

        external:
          container:
            enabled: false
          host: s3.example.com
          port: 443
          secure: true
          region: eu-central-1
          access-key: ${S3_ACCESS_KEY}
          secret-key: ${S3_SECRET_KEY}
          buckets:
            - external-documents
```

The `connections` section is required: without it no per-connection beans are registered. A
connection declared without fields (`documents:`) is allowed with `@EnableTestS3`: a MinIO
container starts with the default settings, and buckets work in auto-discovery mode. A `{}` entry
is not bound by Spring Boot — use `documents:` or provide at least one field.

Connection Container
--------------------

By default, a connection starts its own container with the MinIO preset, but only for tests
annotated with `@EnableTestS3`. The `container` block is optional: it overrides settings or disables
the container with `enabled: false`. The block takes precedence over `host`: when the container is
enabled, the connection uses the container, not an external endpoint. The `container` block alone
does not activate a container — the test class needs `@EnableTestS3`. Without a `container` block,
a connection with `host` set is external, and one without `host` is containerized.

### Presets

| `type`       | Docker image                  | Port | Default readiness                     | Prefetch |
|--------------|-------------------------------|------|---------------------------------------|----------|
| `minio`      | `bitnamilegacy/minio:latest`  | 9000 | HTTP `GET /minio/health/ready`        | yes      |
| `localstack` | `localstack/localstack:3.8.1` | 4566 | log `.*Ready\.\n`                     | no       |
| `seaweedfs`  | `chrislusf/seaweedfs:4.56`    | 8333 | log `.*Start Seaweed S3 API Server.*` | no       |
| `s3mock`     | `adobe/s3mock:5.2.3`          | 9090 | HTTP `GET /`                          | no       |
| `generic`    | none                          | 9000 | none                                  | no       |

`generic` has no defaults: set `docker-image` explicitly, and configure a readiness check if the
image does not start instantly.

### Common container settings

The `container` block inherits the common container settings:

| Property                    | Description                                                                                                     |
|-----------------------------|-----------------------------------------------------------------------------------------------------------------|
| `enabled`                   | Whether the container is enabled in the connection; `true` by default; a test needs `@EnableTestS3` to start it |
| `docker-image`              | Container image; overrides the preset image                                                                     |
| `docker-image-version`      | Image version when it is configured separately                                                                  |
| `wait-timeout-in-seconds`   | Container startup timeout                                                                                       |
| `reuse-container`           | Reuse the container between runs                                                                                |
| `use-pull-always-policy`    | Always pull the image again                                                                                     |
| `command`                   | Container command; overrides the preset command                                                                 |
| `env`                       | Environment variables; override preset variables                                                                |
| `label`                     | Docker labels for the container                                                                                 |
| `attach-container-log`      | Attach the container log to the test log                                                                        |
| `faketime`                  | Mock the container system clock (libfaketime) for `@MockJavaTime`; incompatible with `reuse-container`          |
| `mount-volumes`             | Mounted volumes                                                                                                 |
| `files-to-include`          | Files copied into the container                                                                                 |
| `tmp-fs`                    | tmpfs settings                                                                                                  |
| `capabilities`              | Linux capabilities of the container                                                                             |

### S3 container settings

| Property           | Type    | Description                                                     | Default              |
|--------------------|---------|-----------------------------------------------------------------|----------------------|
| `type`             | enum    | Preset: `minio`, `localstack`, `seaweedfs`, `s3mock`, `generic` | `minio`              |
| `port`             | Integer | S3 API port inside the container                                | Preset port          |
| `directory`        | String  | MinIO data directory; used by the `minio` preset only           | `/tmp/minio-data`    |
| `wait-http-path`   | String  | HTTP readiness path                                             | Preset path          |
| `wait-http-status` | Integer | Expected HTTP status                                            | `200`                |
| `wait-log-message` | String  | Log regex that means readiness                                  | Preset regex         |
| `wait-log-times`   | Integer | How many log lines must match                                   | `1`                  |
| `access-key-env`   | String  | Environment variable name for the access key                    | Preset value, if any |
| `secret-key-env`   | String  | Environment variable name for the secret key                    | Preset value, if any |
| `region-env`       | String  | Environment variable name for the region                        | Preset value, if any |

`wait-log-message` and `wait-http-path` must not be set together: the module fails startup with
an error. An explicitly configured readiness check overrides the preset check.

The MinIO preset receives the command `server <directory>`, and credentials and region are passed
through the preset environment variables. If `access-key` and `secret-key` are not set, the module
defaults are used; setting them explicitly is recommended for predictable access.

External Endpoint
-----------------

To connect to an existing S3, disable the container and configure the endpoint and credentials:

```yaml
integration:
  testing:
    s3:
      connections:
        external:
          container:
            enabled: false
          host: s3.example.com
          port: 443
          secure: true
          region: eu-central-1
          access-key: ${S3_ACCESS_KEY}
          secret-key: ${S3_SECRET_KEY}
          buckets:
            - external-documents
```

| Property     | Type    | Description                                     | Default     |
|--------------|---------|-------------------------------------------------|-------------|
| `host`       | String  | S3 host; required for an external connection    | Not set     |
| `port`       | Integer | S3 API port                                     | `9000`      |
| `access-key` | String  | Access key; required for an external connection | Not set     |
| `secret-key` | String  | Secret key; required for an external connection | Not set     |
| `region`     | String  | Region sent by the client                       | `us-east-1` |
| `secure`     | Boolean | Use TLS for the framework client                | `false`     |

An external connection is validated by the pre-Spring probe: without `host` or credentials the run
fails with a descriptive error, and declared buckets are created if they do not exist yet.

Buckets
-------

`buckets` defines which buckets the module manages.

### Explicit bucket list

When `buckets` is not empty, the module manages exactly those buckets:

* they are listed, cleared and compared in `<diff>`;
* missing buckets are created at startup and restored if the SUT deletes them;
* an `<init>` cannot declare a bucket outside the list — that is an error;
* a full `init` deletes undeclared objects from these buckets, but does not delete the configured
  buckets themselves.

```yaml
buckets:
  - documents
  - archive
default-bucket: documents
```

### Auto-discovery

When `buckets` is not set or is empty, the module manages **all buckets visible to the credentials**
through `ListBuckets`. This is convenient for a local environment, but dangerous in a shared one:

> **Warning:** in auto-discovery mode a full `init` deletes objects that are not declared and
> removes buckets that are not declared. A declaration mistake can delete someone else's data.
> Always set `buckets` explicitly in a shared environment.

The module logs a warning the first time auto-discovery mode is used.

### Default bucket

`default-bucket` is used when `<bucket>` has no name (or an empty name). If `default-bucket` is not
set, the first bucket from `buckets` is used. If `buckets` is empty and no bucket name is provided,
the module fails — set the bucket on the object or configure `default-bucket`.

When `buckets` is not empty, `default-bucket` must belong to that list; otherwise the context does
not start.

Key Patterns
------------

The `keys` section configures groups of objects. A map key is a **prefix**, not a regex or glob:

```yaml
keys:
  "[documents/orders/]":
    type: json
  "[documents/images/]":
    type: bytes
```

Prefixes containing slashes are customarily quoted and wrapped in brackets in YAML, so Spring Boot
does not try to parse them as nested properties.

### Pattern precedence

A pattern can be bucket-qualified (`bucket/prefix`) or bare (`prefix`).

1. The longest bucket-qualified pattern for `bucket/key` is searched first. If one matches, it is
   used — even when some bare pattern is longer.
2. If no bucket-qualified pattern matches, the longest bare pattern for `key` is used.
3. If nothing matches, the connection `content` and `excluded-fields` are used.

Example:

| Patterns                                           | Key                                       | Result                   |
|----------------------------------------------------|-------------------------------------------|--------------------------|
| `test-bucket/in/priority/` and `in/priority/deep/` | `test-bucket/in/priority/deep/order.json` | bucket-qualified pattern |
| `in/longest/` and `in/longest/deep/`               | `test-bucket/in/longest/deep/order.json`  | `in/longest/deep/`       |
| `in/other/`                                        | `test-bucket/in/orders/order.json`        | connection `content`     |

### Pattern settings

| Property            | Type          | Description                                                      |
|---------------------|---------------|------------------------------------------------------------------|
| `type`              | String        | Provider name or fully qualified source class name               |
| `bean-ref`          | String        | Spring bean name of the source                                   |
| `target-class`      | String        | Value class for `json`/`xml`/`yaml`                              |
| `object-mapper-ref` | String        | `ObjectMapper` bean name for `json`/`xml`/`yaml`                 |
| `binary-envelope`   | String        | Binary envelope template                                         |
| `excluded-fields`   | Set\<String\> | Fields excluded from comparison; merged with connection settings |

A pattern may set only `excluded-fields` or only `binary-envelope`; the source and other fields are
inherited from the connection `content`.

Settings Inheritance
--------------------

Settings are merged across three levels:

```
[ Global settings integration.testing.s3.* ]
                    │
                    ▼
[ Connection settings connections.<name>.* ]
                    │
                    ▼
[ Key pattern settings keys.<prefix>.* ]
```

Merge rules:

* simple values are overridden by the child level;
* nested settings are merged recursively;
* `excluded-fields` are unioned: global + connection + pattern;
* `type` and `bean-ref` are mutually exclusive at one level. If a child level sets one of them, the
  other is not inherited from the parent;
* `binary-envelope` is an ordinary field: it can be set without a source, and the envelope wraps
  the inherited source.

The connection `content` is the base for all its patterns. Global `keys` are added to every
connection's patterns and merged by pattern name.

Content Serde
-------------

If `content` or a pattern does not set `type`/`bean-ref`, the format is chosen by Content-Type and
key extension; if nothing is recognized, `string` is used. An explicit source in the configuration
takes precedence over Content-Type.

| Property            | Purpose                                                               |
|---------------------|-----------------------------------------------------------------------|
| `type`              | Provider name (`string`, `json`, `xml`, `yaml`, `bytes`, ...) or FQCN |
| `bean-ref`          | Ready-made Spring bean of the source                                  |
| `target-class`      | Value class for Jackson providers                                     |
| `object-mapper-ref` | `ObjectMapper` bean name for Jackson providers                        |
| `binary-envelope`   | Binary envelope template around the source                            |

`target-class` and `object-mapper-ref` work only with a provider name: `bean-ref` returns a
ready-made bean as is, and a class referenced by FQCN is created by Spring without extra
configuration. `binary-envelope` applies to any source, including `bean-ref` and FQCN.

A codec configured by FQCN is instantiated once per direction. Such a codec must be stateless; use
`bean-ref` for a stateful codec. S3 calls the codec with the standard `TestSerdeContext`: declare
the codec as `SerdeCodec<Object, TestSerdeContext>`. A codec with its own context type is not
supported in S3. See [Serde and Content Types](Serde-and-Content-Types.md) and
[Extensibility](Extensibility.md) for details.

Prefetch
--------

`prefetch` enables background downloads of changed object bodies through MinIO notifications. It is
a best-effort optimization: the recursive listing remains authoritative, and a missed event or an
unavailable listener only means that the regular diff downloads the body.

| Connection                                      | Default                                |
|-------------------------------------------------|----------------------------------------|
| Embedded MinIO                                  | enabled                                |
| External endpoint                               | disabled; enable with `prefetch: true` |
| Embedded LocalStack, SeaweedFS, S3Mock, generic | disabled; the flag is ignored          |

Prefetch is supported by MinIO only. Other S3-compatible implementations do not enable it.

Full `application-test.yml` Example
---------------------------------

The example assumes the test class is annotated with `@EnableTestS3`; without it the containers
do not start.

```yaml
integration:
  testing:
    s3:
      # --- LEVEL 1: global settings ---
      content:
        type: string
      excluded-fields:
        - audit.updatedAt
      keys:
        "[shared/]":
          type: json

      connections:
        # --- LEVEL 2: embedded MinIO ---
        documents:
          container:
            type: minio
            directory: /tmp/minio-documents
          access-key: testAccessKey
          secret-key: testSecretKey
          buckets:
            - documents
            - archive
          default-bucket: documents
          keys:
            # --- LEVEL 3: patterns of this connection ---
            "[documents/orders/]":
              type: json
              target-class: com.example.Order
            "[archive/]":
              type: bytes
            "[documents/private/]":
              excluded-fields:
                - customer.email

        # --- External S3 ---
        external:
          container:
            enabled: false
          host: s3.example.com
          port: 443
          secure: true
          region: eu-central-1
          access-key: ${S3_ACCESS_KEY}
          secret-key: ${S3_SECRET_KEY}
          buckets:
            - external-documents
          content:
            type: json
          keys:
            "[external-documents/public/]":
              type: json
```

Parameter Reference
-------------------

### Global level (`integration.testing.s3.*`)

| Property          | Type                                         | Description                                         | Default                         |
|-------------------|----------------------------------------------|-----------------------------------------------------|---------------------------------|
| `content`         | Serde config                                 | Default content serde for all connections           | Not set; format by Content-Type |
| `keys`            | Map\<String, [`Key`](#pattern-level-keys) \> | Default key patterns for all connections            | Empty                           |
| `excluded-fields` | Set\<String\>                                | Fields excluded from comparison for all connections | Empty                           |
| `connections`     | Map\<String, Connection\>                    | S3 connections; keys are logical names              | Empty                           |

### Connection level (`connections.<name>.*`)

| Property          | Type                                         | Description                                         | Default                 |
|-------------------|----------------------------------------------|-----------------------------------------------------|-------------------------|
| `host`            | String                                       | External S3 host                                    | Not set                 |
| `port`            | Integer                                      | S3 API port                                         | `9000`                  |
| `access-key`      | String                                       | Access key                                          | Not set                 |
| `secret-key`      | String                                       | Secret key                                          | Not set                 |
| `region`          | String                                       | Client region                                       | `us-east-1`             |
| `secure`          | Boolean                                      | TLS for the client                                  | `false`                 |
| `container`       | Container                                    | Container settings or `enabled: false`              | MinIO                   |
| `prefetch`        | Boolean                                      | Background object body download                     | Depends on the endpoint |
| `buckets`         | Set\<String\>                                | Managed buckets; empty means auto-discovery         | Empty                   |
| `default-bucket`  | String                                       | Default bucket for seed objects                     | Not set                 |
| `content`         | Serde config                                 | Default content serde for this connection           | Global                  |
| `keys`            | Map\<String, [`Key`](#pattern-level-keys) \> | Key patterns of this connection                     | Global                  |
| `excluded-fields` | Set\<String\>                                | Fields excluded from comparison; merged with global | Empty                   |

### Pattern level (`keys`)

| Property            | Type          | Description                                                      |
|---------------------|---------------|------------------------------------------------------------------|
| `type`              | String        | Provider name or fully qualified source class name               |
| `bean-ref`          | String        | Spring bean name of the source                                   |
| `target-class`      | String        | Value class for `json`/`xml`/`yaml`                              |
| `object-mapper-ref` | String        | `ObjectMapper` bean name for `json`/`xml`/`yaml`                 |
| `binary-envelope`   | String        | Binary envelope template                                         |
| `excluded-fields`   | Set\<String\> | Fields excluded from comparison; merged with connection settings |

---
[← Back to Main](../README.md)
