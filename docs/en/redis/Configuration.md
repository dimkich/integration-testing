Redis Module Configuration: Parameter Reference
================================================

[Russian version](../../ru/redis/Configuration.md)

All Redis testing parameters are defined in standard Spring Boot configuration files under the
`integration.testing.redis` prefix. Ordinary settings (schemas, codecs, timeouts) live in
`application.yml` / `application-test.yml`. Containers are started by the pre-Spring probe from the
same local configuration; remote sources are not read during that pass.

The settings allow you to declaratively describe Redis connections, automatically inherit common
parameters, and resolve serialization rules without conflicts.

Linking Configuration to Connections
------------------------------------

The key section is the `connections` block. Its keys are **logical connection names**. They are
used in `<init name="...">` and in the `storage` attribute of `<diff>`. Module beans get suffixed
names: `<name>RedisClient`, `<name>SyncState`, `<name>TestDataStorage`, and so on; there is no bean
under the bare connection name.

The framework opens its own connection using the settings below and does **not** use a
`RedisConnectionFactory` from the application. Therefore, the Redis driver used by the system
under test (Jedis, Lettuce, Redisson, a custom client) does not matter, and Spring Data Redis is
not required on the classpath. If the application talks to several Redis instances, declare the
same number of connections:

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          host: "localhost"
          port: 6379

        jedisConnectionFactory:
          host: "localhost"
          port: 6380
```

Transport settings (`timeoutMs`, `ssl`) apply to both the framework client and the replication
connection. The replication stream receives commands of all logical databases; separate key
tracking per database is enabled by `multipleDatabases`.

The names may coincide with application bean names for convenience, but this is not required.
The `connections` section is mandatory: when it is empty, no per-connection beans are registered.
An empty connection declaration (for example, `redissonConnectionFactory:` with no fields) is
allowed: it inherits the global settings and, without its own `host`, starts a container.

There is no automatic fallback for an external endpoint: set `host` and `port` in the connection
itself. If the connection has no `host` and the `container` block does not disable the container,
the connection is containerized — global `integration.testing.redis.host`/`port` do not affect
that choice. The module does not read `embedded.redis.*` or `spring.data.redis.*`.

Redis Container (Testcontainers)
--------------------------------
A connection starts its own Redis container unless the `container` block disables it
(`enabled: false`) or an external `host` is configured in the connection. The `container` block
takes precedence over `host`: an enabled block leads to a container even when `host` is set.
Containers are started only for tests annotated with `@EnableTestRedis`.

Declare the connection in `application.yml` (or `application-<profile>.yml`):

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
```

The default image is `redis:8.0.2-alpine` and the default port is `6379`. Container settings:

| Parameter              | Type    | Default                           | Description                                                                                                  |
|------------------------|---------|-----------------------------------|--------------------------------------------------------------------------------------------------------------|
| `enabled`              | Boolean | `true`                            | whether the container is enabled; `false` uses an external `host`                                            |
| `faketime`             | Boolean | `false`                           | mock the container system clock (libfaketime) for `@MockJavaTime`; cannot be combined with `reuse-container` |
| `docker-image`         | String  | `redis:8.0.2-alpine`              | container image; overrides the default image                                                                 |
| `docker-image-version` | String  | not set                           | image version when it is configured separately                                                               |
| `port`                 | Integer | `6379`                            | Redis port inside the container                                                                              |
| `password`             | String  | not set                           | container password; starts `--requirepass` and is published                                                  |
| `wait-log-message`     | String  | `.*Ready to accept connections.*` | readiness log regex                                                                                          |
| `wait-log-times`       | Integer | `1`                               | how many log lines must match the regex                                                                      |

The common container settings (`command`, `env`, `label`, `wait-timeout-in-seconds`,
`reuse-container`, `use-pull-always-policy`, `attach-container-log`, `mount-volumes`,
`files-to-include`, `tmp-fs`, `capabilities`) work exactly as in the other container modules.

To use an external Redis instead of a container, set `host` in the connection or disable the
container explicitly (`container.enabled: false`); after that, `host`/`port` can also be set
globally. The probe reads the local configuration, so `application.yml` or a profile-specific file
is enough.

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          container:
            enabled: false
          host: localhost
          port: 6379
```

After start, the container publishes the connection properties with the highest precedence:

| Property                | Description                                                      |
|-------------------------|------------------------------------------------------------------|
| `host`                  | container host                                                   |
| `port`                  | mapped Redis port                                                |
| `user`                  | an empty string: the container does not configure an ACL user    |
| `password`              | `container.password` or an empty string                          |
| `container.enabled`     | `true` when the connection uses a container                      |

Application configuration can reference the published properties:

```yaml
spring:
  data:
    redis:
      host: ${integration.testing.redis.connections.redissonConnectionFactory.host}
      port: ${integration.testing.redis.connections.redissonConnectionFactory.port}
      password: ${integration.testing.redis.connections.redissonConnectionFactory.password}
```

When several logical connections share one server, declare the container on one of them and
reference its published properties from the others:

```yaml
integration:
  testing:
    redis:
      connections:
        snapshotTestFactory:
          host: ${integration.testing.redis.connections.redissonConnectionFactory.host}
          port: ${integration.testing.redis.connections.redissonConnectionFactory.port}
          password: ${integration.testing.redis.connections.redissonConnectionFactory.password}
```

> Declarative key-value initialization (`KeyValueStorageInit`) assumes one framework connection per
> server: when two storages point to the same Redis, an empty declaration of one deletes the keys of
> the other.

`container.password` adds `--requirepass` only to the default command. When a custom `command` is
set, add the password to the command yourself. `@EnableTestRedis` starts a container only from a
connection declared in the local configuration; set `host` for an external server.

Inheritance and Deep Merge Pipeline
-----------------------------------

Parameters are not simply copied; they go through a three-level deep merge process from top
to bottom:

```
[ Level 1: Global Settings ] (set directly in `integration.testing.redis.*`)
                 │
                 ▼
  [ Level 2: Connection Settings ] (override globals for a specific connection)
                 │
                 ▼
  [ Level 3: Key Schema Settings ] (define rules for a specific key mask/prefix)
```

### Parameter Merge Rules

**Simple values (String, Integer, Boolean, Long):**

* If a child object's (e.g., a specific schema) field value is `null`, it is replaced by the
  inherited parent value.
* If the child object's field is set, it is kept and the parent value is ignored.

**Lists and Sets (`Set<String>` excludedFields):**

* A union operation is performed. All unique elements from parent lists are added to the child.
* Example: If at global Level 1 you excluded `createdAt`, at Connection Level 2 you added
  `updatedAt`, and at Level 3 (key schema) you added `hits` — the framework will automatically
  exclude all three fields: `createdAt`, `updatedAt`, and `hits`.

**Mutually Exclusive Fields (`bean-ref` and `type`):**

* Inside the record base, each schema component and the key codec (`keyCodec`), `bean-ref` and `type`
  are two mutually exclusive ways to select the source: only one of them can be set. If both are
  set, startup fails.
* If a child configuration sets at least one of these fields, the other one is not inherited from
  the parent. This prevents a conflict where a child component defines `bean-ref` but also inherits
  the parent's `type`.

Complete Parameter Reference
----------------------------

### Global Level Parameters (`integration.testing.redis.*`)

These settings apply to all connections by default.

| Parameter              | Type                      | Description                                                            | Default                      |
|------------------------|---------------------------|------------------------------------------------------------------------|------------------------------|
| `host`                 | String                    | Host for connecting to Redis (client and replicator connect here)      | Not set                      |
| `port`                 | Integer                   | Port for connecting to Redis                                           | Not set                      |
| `user`                 | String                    | Username for Redis authentication (root/blank is treated as null)      | Not set                      |
| `password`             | String                    | Password for authentication                                            | Not set                      |
| `database`             | Integer                   | Default logical database                                               | `0`                          |
| `timeoutMs`            | Integer                   | Connect/read timeout for the framework connection, ms                  | `5000`                       |
| `ssl`                  | Boolean                   | Use TLS for the framework connection                                   | `false`                      |
| `multipleDatabases`    | Boolean                   | Enable key separation by database index (`SELECT`)                     | `false`                      |
| `syncBarrierTimeoutMs` | Long                      | Maximum wait time for the replication sync barrier in milliseconds     | `5000`                       |
| `keyCodec`             | Serde config              | Global key codec configuration                                         | `string`                     |
| `defaultSchema`        | Schema                    | Global default serialization schema                                    | all components — `string`    |
| `excludedFields`       | Set\<String\>             | Global list of fields to exclude from comparison in DTOs/maps          | Empty                        |
| `connections`          | Map\<String, Connection\> | Map of Redis connections, keys are logical connection names            | Empty                        |

### Key Codec Structure (`keyCodec`)

The key codec is a single-slot source: a core serde provider (`string`, `json`, ...), a
Spring Data `RedisSerializer` or a Redisson `Codec`/`RedissonClient`. The
common fields and source selection rules are described in the [Serde overview](../serde/README.md).

| Parameter          | Type   | Description                                                                | Exclusivity                         |
|--------------------|--------|----------------------------------------------------------------------------|-------------------------------------|
| `type`             | String | Core provider name (`string`, `json`, ...) or source fully qualified class | only one of `type`/`bean-ref`       |
| `bean-ref`         | String | Spring bean name of the source                                             | only one of `type`/`bean-ref`       |
| `binary-envelope`  | String | Binary envelope template for keys                                          | —                                   |

### Schema Structure (`defaultSchema`, `schemas.*`)

A schema is described by components — `value`, `hash-key`, `hash-value`, each with its own
single-slot source (a core provider, a Spring Data `RedisSerializer` or a Redisson
`Codec`/`RedissonClient`). Unset components are inherited from the parent schema by the property
merge; a component may set `target-class`, `object-mapper-ref` and `binary-envelope` — the source
(`type`/`bean-ref`) comes from the parent schema.

| Parameter           | Type          | Description                                                                                          | Exclusivity                         |
|---------------------|---------------|------------------------------------------------------------------------------------------------------|-------------------------------------|
| `type`              | String        | Core provider name (`string`, `json`, ...) or source fully qualified class — base for all components | only one of `type`/`bean-ref`       |
| `bean-ref`          | String        | Spring bean name of the source — base for all components                                             | only one of `type`/`bean-ref`       |
| `target-class`      | String        | Target value class for `json`/`xml`/`yaml` providers — base for all components                       | —                                   |
| `object-mapper-ref` | String        | `ObjectMapper` bean name for `json`/`xml`/`yaml` providers — base for all components                 | —                                   |
| `value`             | Serde config  | Codec for plain values and list/set/stream elements                                                  | —                                   |
| `hash-key`          | Serde config  | Codec for hash field keys                                                                            | —                                   |
| `hash-value`        | Serde config  | Codec for hash field values                                                                          | —                                   |
| `ignore`            | Boolean       | `true` — completely ignore keys matching this schema (hide from comparisons); not inherited          | —                                   |
| `excludedFields`    | Set\<String\> | List of value fields to exclude from comparison                                                      | —                                   |

### Record Base

The `type`, `bean-ref`, `target-class` and `object-mapper-ref` fields can be set directly on the
schema level — this is the base for all components: when the configuration is loaded they are
merged into `value`, `hash-key` and `hash-value`, and a value set on a component overrides the
base. If the base does not define a source, components use `string`. `binary-envelope` is not
supported in the base: the envelope is set on each component separately.

```yaml
defaultSchema:
  type: json
  value:
    type: bytes   # the component overrides the base
```

The base is inherited along the same chain (global schema → connection schema → prefix schema),
and `bean-ref` and `type` remain mutually exclusive: a child schema source blocks the inheritance
of the parent source.

Each component is a regular serde core config (see the [Serde overview](../serde/README.md)):

| Parameter           | Type   | Description                                                                | Exclusivity                   |
|---------------------|--------|----------------------------------------------------------------------------|-------------------------------|
| `type`              | String | Core provider name (`string`, `json`, ...) or source fully qualified class | only one of `type`/`bean-ref` |
| `bean-ref`          | String | Spring bean name of the source                                             | only one of `type`/`bean-ref` |
| `target-class`      | String | Target value class for `json`/`xml`/`yaml` providers                       | —                             |
| `object-mapper-ref` | String | `ObjectMapper` bean name for `json`/`xml`/`yaml` providers                 | —                             |
| `binary-envelope`   | String | Binary envelope template for this component                                | —                             |

`target-class` and `object-mapper-ref` can be set both in the record base and on a component (the
component overrides); `binary-envelope` belongs to components only.

Example: each component has its own source and envelope:

```yaml
schemas:
  "redisson.value:":
    value:
      bean-ref: testValueSerializer
      binary-envelope: "{FIX(8, 0)}{LEN(LONG, LE)}{CONTENT}"
    hash-key:
      type: org.springframework.data.redis.serializer.JdkSerializationRedisSerializer
    hash-value:
      type: org.springframework.data.redis.serializer.JdkSerializationRedisSerializer
```

The binary envelope format is described as a template of segments — see
[Binary Envelopes](../serde/Binary-Envelopes.md).

When the source is a Redisson `Codec` (including via `RedissonClient`), the core passes the slot
role to the component: `hash-key` is encoded with the `MapKeyEncoder`/`MapKeyDecoder` pair,
`hash-value` with `MapValueEncoder`/`MapValueDecoder`, and `value` with
`ValueEncoder`/`ValueDecoder`. The same bean can be referenced from all three components — see
[Redisson codec slots](Extensibility.md#redisson-codec-slots).

### Schema Component Inheritance

A schema may configure only some components: the missing ones are inherited from the parent schema
by the property merge. Hierarchy: global `defaultSchema` → connection `defaultSchema` →
`schemas.<prefix>`. By default, every component is the core `string` provider:

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          schemas:
            "user:":
              value:
                type: json        # values are JSON, hash-key/hash-value come from defaultSchema
```

The record base and components are inherited independently of each other, and inside the base and a
component `bean-ref` and `type` are exclusive alternatives: if a child base or component defines its
own source, the parent's source is not mixed in. `binary-envelope` is an ordinary component field: it
can be set without a source, and the envelope is then applied to the inherited source.
`excludedFields` are unioned.

### Connection Level Parameters (`connections.<ConnectionName>.*`)

Describe settings for a specific connection. You can override any Global Level parameters here:

| Parameter           | Type                                                               | Description                                                                  | Inheritance                                                                |
|---------------------|--------------------------------------------------------------------|------------------------------------------------------------------------------|----------------------------------------------------------------------------|
| `host`              | String                                                             | Host for connecting to Redis (client and replicator connect here)            | Overrides global `host`                                                    |
| `port`              | Integer                                                            | Port for connecting to Redis                                                 | Overrides global `port`                                                    |
| `user`              | String                                                             | Username for Redis authentication (root/blank is treated as null)            | Overrides global `user`                                                    |
| `password`          | String                                                             | Password for authentication                                                  | Overrides global `password`                                                |
| `database`          | Integer                                                            | Default logical database for this connection                                 | Overrides global `database`                                                |
| `timeoutMs`         | Integer                                                            | Connect/read timeout for the framework connection, ms                        | Overrides global `timeoutMs`                                               |
| `ssl`               | Boolean                                                            | Use TLS for the framework connection                                         | Overrides global `ssl`                                                     |
| `multipleDatabases` | Boolean                                                            | Enable key separation by database index (`SELECT`)                           | Overrides global `multipleDatabases`                                       |
| `keyCodec`          | Serde config                                                       | Key codec configuration for this connection                                  | Inherits global `keyCodec`; fields are overridden                          |
| `defaultSchema`     | [`Schema`](#schema-structure-defaultschema-schemas)                | Default serialization schema for this connection                             | Inherits global `defaultSchema`; components can be overridden individually |
| `excludedFields`    | Set\<String\>                                                      | List of fields to exclude from comparison in DTOs/maps                       | Merged (Union) with global list                                            |
| `schemas`           | Map\<String, [`Schema`](#schema-structure-defaultschema-schemas)\> | Map of individual schemas for key groups (Level 3). Keys are prefix patterns | Not inherited (defined only at connection level)                           |

Key Pattern Resolution (Longest-Prefix Match)
---------------------------------------------

When any key is received from Redis, the framework must determine which schema to use. The rule is
simple: the most precise (longest) setting wins.

1. The key is converted to a string representation using the key codec.
2. The framework looks for the longest matching prefix among the keys in the `schemas` section: the
   more precise the key pattern, the higher its priority.
3. If a match is found, that schema's configuration is applied.
4. If no match is found, the connection's default schema (`defaultSchema`) is used.

### Search Example

Suppose the following schema configuration is set:

```yaml
schemas:
  "[redisson.TestRedisDto]": # Schema A
    value:
      bean-ref: testValueSerializer
  "[redisson.TestRedisDto.backup]": # Schema B
    ignore: true
```

| Key                                | Longest matching prefix        | Result                            |
|------------------------------------|--------------------------------|-----------------------------------|
| `redisson.TestRedisDto:123`        | `redisson.TestRedisDto`        | Schema A is applied               |
| `redisson.TestRedisDto.backup:999` | `redisson.TestRedisDto.backup` | Schema B is applied (key ignored) |
| `redisson.otherKey`                | No match                       | `defaultSchema` is applied        |

### Pub/Sub Channels

Pub/Sub channels are resolved by the same rules: the channel name is matched against the same
`schemas` prefixes with the same fallback to `defaultSchema`, and the matched `value` codec is
used to (de)serialize the payload. The channel name itself is encoded and decoded with the
connection's `keyCodec`, like key names. This is how pushes are captured and sent; see
[Push-Messages.md](Push-Messages.md) for details.

Replication is awaited through the wait-completion subsystem: after initialization (so data
storage snapshots and diffs are read from a caught-up mirror) and after the test action (so
pushes and mutations are captured before assertions). No extra test properties are needed.

### Escaping Special Characters in YAML

If your keys contain dots, square brackets, or other special characters, wrap the prefixes
in quotes and square brackets: quotes are needed by the YAML parser, and square brackets by Spring
Boot, so that dots and special characters stay part of the mask key.

```yaml
schemas:
  "[redisson.bit]": # Required quotes and brackets when dots are present
    value:
      type: bytes
```

Ignoring Technical Noise (`ignore: true`)
-----------------------------------------

During a test, background application processes often write technical information to Redis
(service logs, background task sessions, lock keys). These changes clutter the `<diff>`
comparison block and can cause test failures due to unpredictable behavior.

You can tell the framework to completely ignore such keys using the `ignore: true` parameter:

```yaml
schemas:
  # Completely ignore all Redisson Lock keys
  "redisson_lock:":
    ignore: true
```

Ignored keys are automatically filtered out and will not appear in comparison reports or
`<diff>` blocks.

Complete Configuration Example (application-test.yml)
------------------------------------------------------

Below is an example of a test environment setup with two Redis connections and hierarchical
serialization overrides, all in `application-test.yml`:

```yaml
integration:
  testing:
    redis:
      # --- LEVEL 1: Global settings ---
      syncBarrierTimeoutMs: 10000   # Wait for replication confirmation up to 10 seconds

      # Exclude technical dates from all DTOs by default
      excludedFields:
        - "createdAt"
        - "updatedAt"

      # All components use the core `string` provider by default
      defaultSchema:
        value:
          type: string
        hash-key:
          type: string
        hash-value:
          type: string

      connections:
        # --- LEVEL 2: "redissonConnectionFactory" connection ---
        redissonConnectionFactory:
          defaultSchema:
            # Override the connection components (e.g. to Jdk serialization)
            value:
              type: "org.springframework.data.redis.serializer.JdkSerializationRedisSerializer"
            hash-key:
              type: "org.springframework.data.redis.serializer.JdkSerializationRedisSerializer"
            hash-value:
              type: "org.springframework.data.redis.serializer.JdkSerializationRedisSerializer"
          schemas:
            # --- LEVEL 3: Schemas for this connection ---
            "[redisson.TestRedisDto]":
              value:
                bean-ref: "testValueSerializer"
              excludedFields:
                - "metrics.hits"   # Additionally exclude the hit counter inside this DTO
            "[redisson.bit]":
              value:
                type: bytes
              hash-key:
                type: bytes
              hash-value:
                type: bytes
            "[redisson.envelope]":
              # Components: each part has its own source and format
              value:
                bean-ref: "testValueSerializer"
                binary-envelope: "{VER(1)}{LEN(INT, BE)}{CONTENT}"
              hash-key:
                type: "org.springframework.data.redis.serializer.JdkSerializationRedisSerializer"
              hash-value:
                type: "org.springframework.data.redis.serializer.JdkSerializationRedisSerializer"
            "redisson_lock:":
              ignore: true

        # --- LEVEL 2: "jedisConnectionFactory" connection ---
        jedisConnectionFactory:
          multipleDatabases: true
          defaultSchema:
            excludedFields:
              - "version"           # Additionally exclude version for this connection
          schemas:
            redisson:
              ignore: true
```

---
[← Back to Home](../README.md)
