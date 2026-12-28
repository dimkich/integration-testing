ZooKeeper Configuration
=======================

[Russian version](../../ru/zookeeper/Configuration.md)

All module settings live under `integration.testing.zookeeper`. Connections are declared in
`integration.testing.zookeeper.connections`; the connection name is also the storage name
used in `<init name="...">` and `<diff storage="...">`.

Connections
-----------

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          connect-string: localhost:2181
        zkContainer:
```

The `connections` section is mandatory: without it no per-connection beans are registered. The
`container` block decides on its own: `enabled: true` (the default) starts a container even when
`connect-string` or `host` is set, while `enabled: false` uses an external endpoint. Without a
`container` block a connection is containerized only when neither `connect-string` nor `host` is
set; the container starts with the `zookeeper:3.9.7` image.

Global Settings
---------------

| Setting                     | Type    | Default  | Description                                                                                                  |
|-----------------------------|---------|----------|--------------------------------------------------------------------------------------------------------------|
| `connect-string`            | String  | —        | full connection string `host1:2181,host2:2181/chroot`                                                        |
| `host`                      | String  | —        | host used as `host:port`                                                                                     |
| `port`                      | Integer | `2181`   | client port                                                                                                  |
| `auth-scheme`               | String  | `digest` | authentication scheme                                                                                        |
| `auth`                      | String  | —        | authentication data `user:password`                                                                          |
| `session-timeout-ms`        | Integer | `30000`  | session timeout                                                                                              |
| `connection-timeout-ms`     | Integer | `10000`  | connection timeout; also the ZooKeeper request and barrier wait deadline                                     |
| `root-path`                 | String  | `/`      | managed subtree                                                                                              |
| `default-schema`            | Schema  | `string` | default node data serde                                                                                      |
| `schemas`                   | Map     | empty    | schemas by absolute normalized path prefix                                                                   |
| `excluded-fields`           | Set     | empty    | fields excluded from the data comparison                                                                     |
| `collapse-deleted-subtrees` | Boolean | `true`   | collapse a deleted subtree into one `delete`                                                                 |
| `watch-changes`             | Boolean | `true`   | track changes with a watch and skip full reads; creates the technical `/.integration-testing-zookeeper` node |

### Batch Limits

The `batch` block sets the size of batched requests. A connection inherits the global values and
may override any of them. A zero or negative value means the default.

| Setting            | Default  | Description                                  |
|--------------------|----------|----------------------------------------------|
| `read-level-paths` | `256`    | paths in one batched level read              |
| `read-paths`       | `512`    | paths in one batched partial read            |
| `write-operations` | `512`    | operations in one batched write              |
| `write-bytes`      | `524288` | approximate data size of one write, in bytes |

```yaml
integration:
  testing:
    zookeeper:
      batch:
        read-level-paths: 256
        read-paths: 512
        write-operations: 512
        write-bytes: 524288
      connections:
        zk:
          batch:
            write-operations: 256
```

Raise the limits only together with the server limits; lower them when the server rejects
batched requests that are too large.

Connection Settings
-------------------

A connection inherits every global setting and may override any of them. It also has a
`container` block.

### Container

| Setting                | Type    | Default               | Description                                          |
|------------------------|---------|-----------------------|------------------------------------------------------|
| `enabled`              | Boolean | `true`                | start a container; `false` uses an external endpoint |
| `docker-image`         | String  | `zookeeper:3.9.7`     | Docker image                                         |
| `docker-image-version` | String  | —                     | image tag                                            |
| `port`                 | Integer | `2181`                | client port inside the container                     |
| `wait-log-message`     | String  | `.*binding to port.*` | readiness regex                                      |
| `wait-log-times`       | Integer | `1`                   | required log matches                                 |

Common container settings (`command`, `env`, `label`, `wait-timeout-in-seconds`,
`reuse-container`, `use-pull-always-policy`, `attach-container-log`, `mount-volumes`,
`files-to-include`, `tmp-fs`, `capabilities`, `faketime`) work as in the Redis and S3 modules.

The container starts with:

* `ZOO_STANDALONE_ENABLED=true`;
* `ZOO_ADMINSERVER_ENABLED=false`;
* `ZOO_4LW_COMMANDS_WHITELIST=ruok,stat`;
* `ZOO_CFG_EXTRA=zookeeper.extendedTypesEnabled=true`, so the SUT may use container and
  TTL nodes; a custom `port` also adds `clientPort=<port>`.

Do not enable `container.faketime` for ZooKeeper by default: session timeout and TTL are
calculated by the server's real clock.

### Published Properties

After startup the container publishes the connection properties with the highest precedence:

| Property            | Value              |
|---------------------|--------------------|
| `host`              | container host     |
| `port`              | mapped client port |
| `connect-string`    | `host:mappedPort`  |
| `container.enabled` | `true`             |

The application may reference them:

```yaml
spring:
  cloud:
    zookeeper:
      connect-string: ${integration.testing.zookeeper.connections.zk.connect-string}
```

External ZooKeeper:

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          container:
            enabled: false
          connect-string: zk1:2181,zk2:2181
          session-timeout-ms: 10000
```

If the container is disabled and neither `connect-string` nor `host` is set, startup fails.

Multiple Connections
--------------------

Several independent connections are supported. Do not point two connections at the same
server with overlapping `root-path` values: their full declarations would remove each
other's nodes.

Path Schemas
------------

A schema is selected by the longest matching path prefix; when nothing matches, the
connection `default-schema` is used. A pattern must be an absolute normalized path (a leading
`/`, no trailing slash, no `//`, `.` or `..` segments); invalid patterns fail at startup instead
of silently matching nothing. In YAML, keys containing `/` use bracket notation:

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          root-path: /test
          default-schema:
            type: string
          excluded-fields:
            - updatedAt
          schemas:
            "[/test/config]":
              type: json
              target-class: com.example.AppConfig
            "[/test/raw]":
              type: bytes
            "[/test/locks]":
              ignore: true
```

A schema is a regular serde config: `type`, `bean-ref`, `target-class`,
`object-mapper-ref`, `binary-envelope`, `excluded-fields`. Fields not set in a path schema
are inherited from the connection `default-schema` and then from the global schema. All configured
schemas, including ignored ones, are resolved during context startup: an unknown `type`, a missing
`bean-ref` or `object-mapper-ref` fails startup instead of the first test.

`ignore: true` takes the whole subtree out of management: no snapshot, no cleanup, and no
declarations below it. The flag is inherited the same way: a path schema or `default-schema`
that does not set `ignore` keeps the inherited value, while an explicit `ignore: false` overrides
it. An `ignore: true` in `default-schema` hides every path without a matching schema; an explicit
schema with `ignore: false` brings its subtree back into management. An ignored
subtree nested under a managed node prevents deleting that node: a full clear or a declaration
that removes the parent fails with an explanatory `IllegalStateException`. Keep ignored roots
outside the managed tree or remove such a parent manually.

`root-path`
-----------

`root-path` restricts everything: reading, seeding and removal. The default is `/`, which is
the whole tree except the protected `/zookeeper` and `/.integration-testing-zookeeper`. On a
shared ZooKeeper always configure a dedicated subtree such as `/test` or the application's
namespace. A blank value means `/` and trailing `/` characters are stripped; an invalid path
or a path inside the reserved subtrees fails at startup.

The `root-path` itself is not part of the snapshot and is not removed. On a declaration, when
it is missing, it and all its missing ancestors are created as persistent parents. If it is
ephemeral, a declaration fails.

Full Example
------------

```yaml
integration:
  testing:
    zookeeper:
      session-timeout-ms: 15000
      collapse-deleted-subtrees: true
      excluded-fields:
        - updatedAt
      connections:
        zk:
          container:
            docker-image: zookeeper:3.9.7
          root-path: /test
          default-schema:
            type: string
          schemas:
            "[/test/config]":
              type: json
              target-class: com.example.AppConfig
            "[/test/locks]":
              ignore: true
```

---
[← Back to Home](../README.md)
