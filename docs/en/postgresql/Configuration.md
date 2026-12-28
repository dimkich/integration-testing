PostgreSQL Module Configuration
===============================

[Russian version](../../ru/postgresql/Configuration.md)

Storage settings are configured in standard Spring Boot files (`application.yml`,
`application-test.yml`, etc.) under the `integration.testing.postgresql` prefix. Containers are
started by the pre-Spring probe from the local configuration: `application*.yml`, local
`spring.config.import`, test properties. Remote sources are not read during that pass.

The framework opens its own JDBC connections using these settings. It does not need the application
`DataSource` bean, but the application and the test must use the same database; otherwise the diff
does not see application changes.

## Connections

A key in `connections` is a storage name. It is used in XML:

```xml
<init type="SqlStorageSetup" name="dataSource">...</init>
<init type="SqlStorageInit" name="dataSource">...</init>
<diff storage="dataSource">...</diff>
```

The name can be arbitrary, for example `dataSource`, `orders`, or `billing`. It does not have to match
an application `DataSource` bean name.

### Global Parameters

Global parameters provide defaults for every connection:

| Parameter     | Type    | Description                       | Default |
|---------------|---------|-----------------------------------|---------|
| `host`        | String  | PostgreSQL host                   | not set |
| `port`        | Integer | PostgreSQL port                   | not set |
| `database`    | String  | Database name                     | not set |
| `user`        | String  | User                              | not set |
| `password`    | String  | Password                          | not set |
| `connections` | Map     | Connections keyed by storage name | empty   |

A containerized connection does not need these values: after startup the container publishes
`host`, `port`, `database`, `user`, and `password`. For an external database, set them in the
connection itself: global values do not change the container-or-external choice.

### PostgreSQL Container

A connection starts its own PostgreSQL container unless an external `host` is configured.
Containers are started only for tests annotated with `@EnableTestPostgreSQL`.

Declare the connection in `application.yml` (or `application-<profile>.yml`):

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

The default image is `postgres:16-alpine`, the port is `5432`, the user is `postgresql`, the
password is `letmein`, and the database is `test_db`. Container settings:

| Parameter              | Type    | Default                                              | Description                                                       |
|------------------------|---------|------------------------------------------------------|-------------------------------------------------------------------|
| `enabled`              | Boolean | `true`                                               | whether the container is enabled; `false` uses an external `host` |
| `docker-image`         | String  | `postgres:16-alpine`                                 | container image; overrides the default image                      |
| `docker-image-version` | String  | not set                                              | image version when specified separately                           |
| `port`                 | Integer | `5432`                                               | PostgreSQL port inside the container                              |
| `user`                 | String  | `postgresql`                                         | user created by the container                                     |
| `password`             | String  | `letmein`                                            | password of that user                                             |
| `database`             | String  | `test_db`                                            | database created by the container                                 |
| `init-script-path`     | String  | not set                                              | classpath SQL file executed during container initialization       |
| `wait-log-message`     | String  | `.*database system is ready to accept connections.*` | readiness regex matched against the log                           |
| `wait-log-times`       | Integer | `2`                                                  | how many log lines must match the regex                           |

Common container settings (`command`, `env`, `label`, `wait-timeout-in-seconds`, `reuse-container`,
`use-pull-always-policy`, `attach-container-log`, `faketime`, `mount-volumes`, `files-to-include`,
`tmp-fs`, `capabilities`) work as in the other container modules.

To use an external database instead of a container, set `host` in the connection or disable the
container explicitly. The probe sees the whole local configuration, so an external `host` in
`application.yml` or a profile-specific file is enough. If you need a container with a non-standard
endpoint, set `container.enabled: false` and `host` in the same place.

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
          container:
            enabled: false
          host: localhost
          port: 5432
          database: test_db
          user: test_user
          password: test_password
```

After startup the container publishes the connection properties with the highest precedence:

| Property            | Description                                  |
|---------------------|----------------------------------------------|
| `host`              | container host                               |
| `port`              | mapped PostgreSQL port                       |
| `database`          | database created by the container            |
| `user`              | user created by the container                |
| `password`          | password of that user                        |
| `container.enabled` | `true` — the connection uses a container     |

Application configuration can reference the published properties:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${integration.testing.postgresql.connections.dataSource.host}:${integration.testing.postgresql.connections.dataSource.port}/${integration.testing.postgresql.connections.dataSource.database}
  liquibase:
    user: ${integration.testing.postgresql.connections.dataSource.user}
    password: ${integration.testing.postgresql.connections.dataSource.password}
```

The historical `embedded.postgresql.schema` property was the database name. The new scheme uses the
plain `database` field; `@EnableTestPostgreSQL` starts a container only from a connection declared
in the local configuration and does not read `postgresql.properties`.

### Connection Parameters

Each connection can override the global values:

| Parameter              | Type    | Description                                            | Default  |
|------------------------|---------|--------------------------------------------------------|----------|
| `host`                 | String  | PostgreSQL host                                        | global   |
| `port`                 | Integer | PostgreSQL port                                        | global   |
| `database`             | String  | Database name                                          | global   |
| `user`                 | String  | User                                                   | global   |
| `password`             | String  | Password                                               | global   |
| `container`            | Object  | Container settings; `null` means the default container | `null`   |
| `defaultSchema`        | String  | Schema for unqualified names and diff keys             | `public` |
| `batchSize`            | int     | Deprecated; use `dbunit.batch-size`                    | `10000`  |
| `sequenceRestartValue` | long    | `RESTART WITH` value for connection sequences          | `1`      |
| `columns`              | Map     | Per-column settings                                    | empty    |

Global `host`, `port`, `database`, `user`, and `password` are defaults. For a containerized
connection they are overridden by the properties published by the container, and the
container-or-external choice is decided by `host` in the connection itself.

`defaultSchema` affects how names such as `users` and `orders` are resolved. If the tables live in a
different schema, set `defaultSchema` or use fully qualified `schema.table` names.

The same value controls the table prefix in `<diff>` row keys: tables from
`defaultSchema` use a bare name (`users/1`), while tables from other schemas keep the schema
(`billing.users/1`).

Two connections. The container is declared in `application-test.yml`:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

The remaining settings live in `application-test.yml` (the `dataSource` connection is declared above):

```yaml
integration:
  testing:
    postgresql:
      connections:
        billing:
          host: db.example.test
          port: 5432
          database: billing
          user: test_user
          password: test_password
          defaultSchema: billing
```

### Sequence Restart

When the state is reset around test boundaries, the framework executes the following for sequences
owned by the managed tables:

```sql
ALTER SEQUENCE <sequence> RESTART WITH <sequenceRestartValue>
```

`sequenceRestartValue` defaults to `1`. It is configured per connection and applies to every
sequence of that connection.

There are two common ways to separate fixture IDs from IDs generated by the system under test:

1. Fixtures use IDs starting at `1000`, and the SUT generates IDs starting at `1`. Leave
   `sequenceRestartValue: 1`.
2. Fixtures use IDs starting at `1`, and the SUT must generate IDs starting at `1000`. Set
   `sequenceRestartValue: 1000` (or higher).

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
          # ...
          sequenceRestartValue: 1000
```

The value must be greater than the maximum explicit ID in the fixtures of every table. Otherwise, the
first SUT `INSERT` can receive an already used ID and fail with a duplicate key error. The setting
also shifts generated IDs and diff keys, so tests that assert absolute IDs must be updated.

If a single table needs a different value, override it with an SQL query in the test after the
automatic sequence reset.

### DBUnit Settings

DBUnit settings are declared on two levels and inherited: the module
`integration.testing.postgresql.dbunit.*`, then the connection
`integration.testing.postgresql.connections.<name>.dbunit.*`. By default, PostgreSQL uses DBUnit with
`qualified-table-names`, `allow-empty-fields`, and `batched-statements`, and `batch-size` is `10000`.
Main parameters: `allow-empty-fields`, `batched-statements`, `case-sensitive-table-names`,
`qualified-table-names`, `datatype-warning`, `batch-size`, `fetch-size`, `escape-pattern`,
`table-type`, `datatype-factory`, `properties`, and the nested `flat-xml.*` and `replacement.*`
(`null-tokens`, `objects`, `substrings`, `strict-replacement`). A custom `datatype-factory` must keep
support for PostgreSQL-specific types (json/jsonb, hstore, arrays, enums, etc.).

## Diff Shape in XML

The diff shape is not configurable: `<diff>` follows the general rules — the
operation is the `insert`, `update` or `delete` tag and the identifier is the `key` attribute (see
[Storage Changes](../Storage-Diff.md) and [Data and Diff](Data-and-Diff.md)). A PostgreSQL row key
is always text (`[schema.]table/pk`; composite PK values are comma-separated, a table without a PK
uses a row hash); object keys apply to maps inside values when their type is structured. The former `integration.testing.storage.storages` section with
`keyType`, `valueType` and `changeType` is no longer read; if it is still present in the
configuration, it can be removed.

## Column Settings

The `columns` section overrides serde and excludes data from the diff. The key is
`table.column` or `schema.table.column`.

In YAML, a key containing dots must be quoted and wrapped in brackets:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
          columns:
            "[public.users.metadata]":
              type: json
              target-class: com.example.UserMetadata
            "[public.users.technical_note]":
              ignore: true
            "[public.events.payload]":
              type: json
              excludedFields:
                - secret
                - metrics.internal
```

Supported fields:

| Field               | Type          | Purpose                                                    |
|---------------------|---------------|------------------------------------------------------------|
| `type`              | String        | Serde provider name or fully qualified class name          |
| `bean-ref`          | String        | Name of a Spring bean with a ready serializer/deserializer |
| `target-class`      | String        | Value class for `json`/`xml`/`yaml`                        |
| `object-mapper-ref` | String        | `ObjectMapper` bean name for Jackson formats               |
| `binary-envelope`   | String        | Binary envelope template                                   |
| `ignore`            | boolean       | Exclude the whole column from the diff                     |
| `excludedFields`    | Set\<String\> | Nested fields to exclude from the diff                     |

`ignore` excludes the column only from comparison. Audit and revert still use the full value, so such
columns are restored correctly.

`excludedFields` removes the listed nested fields from both states, before and after. Paths are
dot-separated; the rule also applies to elements of JSON arrays.

Primary-key columns cannot be listed in `ignore` or `excludedFields`: they identify a row, so
metadata preparation fails. For a table without a primary key, the whole tuple remains the identity:
`ignore` hides the value from the diff, but changing only that column still appears as a row delete
and insert.

Serde fields are inherited from the shared configuration. See [Types and Serde](Types-and-Serde.md)
and the [Serde overview](../serde/README.md) for details and examples.

## Environment Requirements

The PostgreSQL technical account must be able to:

* connect to the required database;
* create the service journal table, sequence, functions, and triggers in the schema;
* create and drop triggers on the tested tables;
* execute `SET session_replication_role` (normally this is available only to a superuser or a role
  explicitly granted this privilege);
* execute `ALTER SEQUENCE ... RESTART` for sequences owned by the tested tables;
* read from and write to the service journal table.

If the tests use `hstore` columns, the extension must be installed beforehand:

```sql
CREATE EXTENSION IF NOT EXISTS hstore;
```

The module expects the standard `bytea_output = 'hex'`. With `bytea_output = 'escape'`, the value is
not decoded: the converter keeps the escape literal as `byte[]`, so it renders incorrectly in XML.
Use `hex`.

Service journal tables (the legacy `_it_audit_log` and `_it_postgres_journal_*` tables) are excluded
from metadata. DBUnit fixtures are not filtered: do not add these tables to a dataset. Do not clear or
modify them manually.

`@EnableTestPostgreSQL` activates the PostgreSQL containers declared in the local configuration
(`application.yml`, `application-<profile>.yml`): the probe does not read remote sources. For an
external database, set `host` in the connection and, if needed, disable the container with
`container.enabled: false`.

## Complete Example

`application-test.yml` — the container:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

`application-test.yml` — storage and application settings:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${integration.testing.postgresql.connections.dataSource.host}:${integration.testing.postgresql.connections.dataSource.port}/${integration.testing.postgresql.connections.dataSource.database}
  liquibase:
    user: ${integration.testing.postgresql.connections.dataSource.user}
    password: ${integration.testing.postgresql.connections.dataSource.password}

integration:
  testing:
    postgresql:
      connections:
        dataSource:
          defaultSchema: public
          batchSize: 5000
          columns:
            "[public.documents.content]":
              ignore: true
            "[public.events.payload]":
              type: json
              excludedFields:
                - secret
```

---
[← Back to documentation](../README.md)
