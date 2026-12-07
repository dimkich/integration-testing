PostgreSQL Module Configuration
===============================

[Russian version](../../ru/postgresql/Configuration.md)

Storage settings are configured in standard Spring Boot files (`application.yml`,
`application-test.yml`, etc.) under the `integration.testing.postgresql` prefix. Container
declarations and their settings are read from `bootstrap.yml` (or `bootstrap-<profile>.yml`):
Spring Cloud creates the bootstrap environment before `application.yml` is loaded.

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
`host`, `port`, `database`, `user`, and `password`. For an external database, set the values
explicitly, either globally or per connection.

### PostgreSQL Container

A connection starts its own PostgreSQL container unless an external `host` is configured.
Containers are started only for tests annotated with `@EnableTestPostgreSQL`: the annotation is
checked by `NamedContainerRegistrar` through `JunitExtension`.

Declare the connection in `bootstrap.yml` (or `bootstrap-<profile>.yml`):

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

Common Playtika settings (`command`, `env`, `label`, `wait-timeout-in-seconds`, `reuse-container`,
`use-pull-always-policy`, `mount-volumes`, `files-to-include`, `tmp-fs`, `capabilities`) work as in
the other container modules.

To use an external database instead of a container, set `host` in the connection (or globally), or
disable the container explicitly. The bootstrap phase does not read `application.yml`: when the
external `host` is configured only there, bootstrap does not see it and declares a container. In
this case, add `container.enabled: false` and `host` to bootstrap, or do not declare the
connection in bootstrap at all.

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
plain `database` field; `@EnableTestPostgreSQL` no longer enables Playtika `embedded-postgresql`
and does not read `postgresql.properties`. The annotation also does not enable the global Playtika
`embedded.containers.enabled` flag: if the test stack uses other Playtika embedded modules (for
example, Vault or Elasticsearch), enable it explicitly in `bootstrap.yml`:

```yaml
embedded:
  containers:
    enabled: true
```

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
| `batchSize`            | int     | JDBC batch size for DBUnit fixture loading             | `10000`  |
| `sequenceRestartValue` | long    | `RESTART WITH` value for connection sequences          | `1`      |
| `columns`              | Map     | Per-column settings                                    | empty    |

`defaultSchema` affects how names such as `users` and `orders` are resolved. If the tables live in a
different schema, set `defaultSchema` or use fully qualified `schema.table` names.

The same value controls the table prefix in `<diff>` row keys: tables from
`defaultSchema` use a bare name (`users/1`), while tables from other schemas keep the schema
(`billing.users/1`).

Two connections. The container is declared in `bootstrap-test.yml`:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
```

The remaining settings live in `application-test.yml`:

```yaml
integration:
  testing:
    postgresql:
      connections:
        dataSource:
          defaultSchema: public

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

## Diff Shape in XML

The diff shape is not configurable: `<diff>` follows the general rules — the
operation is the `insert`, `update` or `delete` tag and the identifier is the `key` attribute (see
[Storage Changes](../Storage-Diff.md) and [Data and Diff](Data-and-Diff.md)). A PostgreSQL row key
is always text (`[schema.]table/pk`); object keys apply to maps inside values when their type is
structured. The former `integration.testing.storage.storages` section with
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

Service journal tables (the legacy audit log and `_it_postgres_journal_` tables) are excluded from
metadata. DBUnit fixtures are not filtered: do not add these tables to a dataset. Do not clear or
modify them manually.

`@EnableTestPostgreSQL` activates the PostgreSQL containers declared in `bootstrap.yml`. For an
external database, declare the connection with `container.enabled: false` and `host` in bootstrap,
or do not declare it in bootstrap at all and set `host` in `application.yml`.

## Complete Example

`bootstrap-test.yml` — the container:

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
