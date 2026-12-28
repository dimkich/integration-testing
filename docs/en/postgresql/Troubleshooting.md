Troubleshooting
===============

[Russian version](../../ru/postgresql/Troubleshooting.md)

## The Diff Is Empty Although the Application Changed Data

Check the following:

1. **Connection name.** `name` in `<init>` and the `storage` attribute in `<diff>` must match a key in
   `integration.testing.postgresql.connections`.
2. **Same database.** The framework opens its own JDBC connection. If the application writes to a
   different database (another JDBC URL), the diff sees nothing.
3. **`defaultSchema`.** For unqualified table names, the module looks in `defaultSchema`.
4. **Triggers.** Changes made under `session_replication_role = 'replica'` or with disabled triggers
   are not captured.
5. **Initial state.** The diff is relative to the state immediately before the test action (after its
   `init`), not to an empty database.

If there are no errors and the diff is still empty, check that the table existed in the database
when `SqlStorageSetup` was applied: the table list and the triggers on them are fixed at that moment
(see "DDL Was Not Picked Up").

## `PostgreSQL connection '...' is not configured`

`integration.testing.postgresql.connections` has no connection with that name. This is a connection
configuration error, not a wrong `name` in XML. Remember that the connection name is not necessarily
an application `DataSource` bean name.

## `TestDataStorage '...' not found`

`SqlStorageSetup`, `SqlStorageInit`, or `OnTableChangeInit` references an unknown storage. Make sure
that:

* the connection is declared in `connections`;
* `@EnableTestPostgreSQL` is present on the test class;
* the name in XML matches the connection key.

## `Table '...' is not registered in the storage`

No table with that name was found in the database. Possible causes:

* a typo in the name (`tablesToClear`, `tablesToLoad`, and other `<init>` elements);
* an unqualified name is looked up in `defaultSchema`, so a table from another schema is written as
  `schema.table`;
* the table did not exist yet when `SqlStorageSetup` was applied.

## Permission Errors

If test startup fails while creating the journal, functions, or triggers, the account lacks
privileges. It needs permission to:

* create a table, sequence, functions, and triggers in the schema;
* create and drop triggers on the tested tables;
* read and modify data of the tested tables (fixture loading, clearing, and revert);
* execute `SET session_replication_role`;
* execute `ALTER SEQUENCE ... RESTART`;
* read from and write to the service journal.

In a test environment, the simplest option is to use the schema owner or a dedicated role with
explicit grants. If `SET session_replication_role` is forbidden, the module cannot load fixtures or
execute service SQL transitions.

## `bytea` Renders Incorrectly with `bytea_output = 'escape'`

Check the PostgreSQL setting:

```sql
SHOW bytea_output;
```

The module expects `hex`. With `escape`, the value is not decoded: the escape literal stays a
`byte[]` and renders incorrectly as Base64.

## Column Conversion Error

A message such as:

```text
Failed to convert PostgreSQL column public.events.payload of type jsonb
```

means that the column converter — built-in or configured in `columns` — could not convert the value.
Check:

* `type`/`bean-ref` for the column;
* `target-class` when `json` is used;
* `binary-envelope`, when set: the data must match the template;
* whether the JSON structure really matches the expected DTO.

If a custom converter is configured, there is no built-in fallback. Fix the configuration or the
converter itself.

## Table Without a Primary Key

If a table has no primary key, the row key in the diff is the first 16 hex characters of SHA-256 of
the row text. An update appears as a deleted old row and an added new row. This is expected behavior.

Add a primary key if you need stable keys and convenient reverts. For a composite key, prefer columns
with simple values.

## `hstore` Does Not Work

Make sure the extension is installed in the database:

```sql
CREATE EXTENSION IF NOT EXISTS hstore;
```

Without the extension, PostgreSQL cannot create an `hstore` column and the test fails at the schema
stage.

## No `change` Attribute in the Diff

The `change` attribute no longer exists: the operation is the element tag — `insert`, `update` or
`delete`. The former `integration.testing.storage.storages.*.changeType` setting is not read. If the
expected record is missing from the diff, check that the change went through the PostgreSQL triggers
and that the column is not excluded (`ignore`, `excludedFields`).

## DBUnit Data Was Not Loaded

`SqlStorageSetup` only registers the dataset. To load data into a table, use `SqlStorageInit`:

```xml
<init type="SqlStorageInit" name="dataSource">
    <tablesToLoad>users</tablesToLoad>
</init>
```

or `loadAllTables="true"`. Also check that `SqlStorageSetup` has `dbUnitPath` (without it
`tablesToLoad` and `loadAllTables` silently load nothing), that the table exists in the dataset, and
that the name matches.

## DDL Was Not Picked Up

Run schema and structure changes in `SqlStorageSetup`. Every time it is applied, the module rereads
the table structure: it invalidates the metadata cache, attaches triggers, and clears the journal and
the current state. DDL executed elsewhere in the test does not refresh the metadata: a new table or
column does not appear in the diff until the next `SqlStorageSetup` application.

## Testcontainers / Docker Errors

In container mode, make sure Docker is running and accessible, the test is marked with
`@EnableTestPostgreSQL`, the right profile is active, and the connection is declared in the local
configuration (`application*.yml`, a local `spring.config.import`, test properties): the probe does
not see remote sources or `@PropertySource`/`@DynamicPropertySource` on application configuration
classes. Typical messages:

* `PostgreSQL container for connection '...' failed to start with image ...` — the container failed
  to start;
* `PostgreSQL connection '...' is not visible in the local configuration used by the probe` — the
  declaration came from a source the probe does not read;
* `PostgreSQL connection '...' container specification changed after the probe` — the fully resolved
  configuration changed the container settings;
* `PostgreSQL connection '...' is containerized, but the probe did not start a container for it` —
  no container was started during the probe.

For an external database, set `host`, `port`, `database`, `user`, and `password` (in the connection
or globally). Without a `container` block, a configured `host` disables the container; with a
`container` block, disable it with `container.enabled: false`. If `host` is not set, the error is
`PostgreSQL connection '...' has no host: ...`.

---
[← Back to documentation](../README.md)
