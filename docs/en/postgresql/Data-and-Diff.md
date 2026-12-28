Data and Diff
=============

[Russian version](../../ru/postgresql/Data-and-Diff.md)

A PostgreSQL test usually has two parts:

1. **Preparation.** In `<init>` you create the schema, load a DBUnit dataset, and optionally run SQL.
2. **Verification.** In `<diff>` you describe which rows and columns should change after the
   application code runs.

## SqlStorageSetup

`SqlStorageSetup` configures the storage for its scope: a declaration in a container applies to all
nested cases. It runs SQL files, inline SQL, and registers datasets.

```xml
<init type="SqlStorageSetup" name="dataSource">
    <sqlFilePath>schema.sql</sqlFilePath>
    <sql>ALTER TABLE users ADD COLUMN IF NOT EXISTS email VARCHAR(255)</sql>
    <dbUnitPath>db-data.xml</dbUnitPath>
    <dbUnitPath format="json">db-data.json</dbUnitPath>
</init>
```

| Attribute/Element | Description                                                                                              |
|-------------------|----------------------------------------------------------------------------------------------------------|
| `name`            | Connection name from `integration.testing.postgresql.connections`                                        |
| `sqlFilePath`     | Classpath SQL file paths; executed in order                                                              |
| `sql`             | Inline SQL; executed after `sqlFilePath`                                                                 |
| `dbUnitPath`      | Dataset paths; element text is a classpath path, `format` is the format (default `humanXml`); repeatable |

`dbUnitPath` only registers datasets. Data is loaded later by `SqlStorageInit` with
`tablesToLoad` or `loadAllTables="true"`. Formats can be mixed in one `SqlStorageSetup`.

Run DDL in `SqlStorageSetup`: when the SQL changes, the module invalidates the metadata cache and
re-reads the table structure.

## SqlStorageInit

`SqlStorageInit` prepares the state before a specific case or part.

```xml
<!-- Load the users table from the DBUnit dataset -->
<init type="SqlStorageInit" name="dataSource">
    <tablesToLoad>users</tablesToLoad>
</init>

<!-- Clear orders and load users -->
<init type="SqlStorageInit" name="dataSource">
    <tablesToClear>orders</tablesToClear>
    <tablesToLoad>users</tablesToLoad>
</init>

<!-- Load all dataset tables -->
<init type="SqlStorageInit" name="dataSource" loadAllTables="true"/>

<!-- Run SQL after loading the data -->
<init type="SqlStorageInit" name="dataSource">
    <tablesToLoad>users</tablesToLoad>
    <sql>UPDATE users SET name = 'Init' WHERE id = 1</sql>
</init>
```

| Attribute/Element | Description                                        |
|-------------------|----------------------------------------------------|
| `name`            | Connection name                                    |
| `tablesToClear`   | Tables to clear                                    |
| `tablesToLoad`    | Tables to load from the DBUnit dataset             |
| `loadAllTables`   | `true` loads every dataset table                   |
| `sql`             | SQL statements executed after clearing and loading |

If a table is listed in both `tablesToClear` and `tablesToLoad`, it is loaded from the dataset.
`tablesToClear` without `tablesToLoad` leaves the table empty.

Loading a table replaces its contents: existing rows are deleted, then the dataset rows are inserted.

Table lists are comma-separated. Use fully qualified names (`public.users`) when the same table name
exists in different schemas.

## Datasets

A dataset is declared by a `<dbUnitPath>` element: the element text is a classpath path and the
optional `format` attribute names the format. The element is repeatable; when `format` is omitted,
`humanXml` is used.

| `format`   | Format                                                                                                       |
|------------|--------------------------------------------------------------------------------------------------------------|
| `humanXml` | Current human readable XML: table is a tag, row repeats the tag, columns are nested tags                     |
| `flatXml`  | DBUnit Flat XML: column values are row attributes                                                            |
| `xml`      | DBUnit XML: `<dataset><table name="..."><column>...</column><row><value>...</value></row></table></dataset>` |
| `yaml`     | DBUnit YAML: `table -> array of rows`                                                                        |
| `json`     | DBUnit JSON: `{"table": [rows]}`                                                                             |
| `csv`      | DBUnit CSV: a directory with `table-ordering.txt` and `<table>.csv`                                          |
| `xls`      | DBUnit Excel: workbook sheets are tables; requires Apache POI on the classpath                               |

The format is set by the `format` attribute: when omitted, `humanXml` is used; an empty
`format=""` is an error. For CSV, `format="csv"` points to a directory with `table-ordering.txt`.

### humanXml

The current custom XML: each table is a tag, each row repeats that tag, and columns are nested tags:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<dataset>
    <users>
        <id>1</id>
        <name>Alice</name>
        <email>alice@example.com</email>
    </users>
    <users>
        <id>2</id>
        <name>Bob</name>
        <email>bob@example.com</email>
    </users>

    <documents>
        <id>100</id>
        <status>NEW</status>
        <!-- NULL in the database; an empty tag would mean an empty string. -->
        <content null="true"/>
    </documents>
</dataset>
```

`humanXml` rules:

* `null="true"` sets SQL `NULL`; an empty tag is an empty string.
* Field order inside a row does not matter. A table's columns are the union of all fields across all
  rows in first-appearance order; a field omitted in a row is `NULL`.
* A duplicate field in one row is an error.
* `DOCTYPE`, external entities and external DTDs are not supported: a document with
  `<!DOCTYPE ...>` is rejected during parsing. The same restrictions apply to XML read by
  migrations (see [Migrating to 0.4.0](../Migration.md)).

### flatXml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<dataset>
    <users id="1" name="Alice" email="alice@example.com"/>
    <users id="2" name="Bob"/>
</dataset>
```

A missing attribute is `NULL`; an empty attribute is an empty string. Columns are collected across
all rows in first-appearance order (column sensing is enabled by default; with
`flat-xml.column-sensing: false`, columns missing from the first row are ignored with a warning).

### xml

```xml
<?xml version="1.0" encoding="UTF-8"?>
<dataset>
    <table name="users">
        <column>id</column>
        <column>name</column>
        <column>email</column>
        <row>
            <value>1</value>
            <value>Alice</value>
            <value></value>
        </row>
        <row>
            <value>2</value>
            <value>Bob</value>
            <null/>
        </row>
    </table>
</dataset>
```

Columns are listed explicitly; `<null/>` sets SQL `NULL`, an empty `<value/>` is an empty string.

### yaml and json

```yaml
users:
  - id: 1
    name: Alice
    data:
      active: true
  - id: 2
    name: Bob
    data: null
  - id: 3
    name: Carol
```

```json
{
  "users": [
    {"id": 1, "name": "Alice", "data": {"active": true}},
    {"id": 2, "name": "Bob", "data": null},
    {"id": 3, "name": "Carol"}
  ]
}
```

The root is an object `table -> array of rows`. Rules for `yaml` and `json`:

* `null` and a missing field are SQL `NULL`; an empty string `""` remains an empty string.
* Numbers and booleans are cast to the PostgreSQL column type.
* Nested objects and arrays are serialized to compact JSON text and suit `json`/`jsonb` columns.
* A table's columns are the union of all row fields in first-appearance order.

### csv

A CSV dataset is a classpath directory with a `table-ordering.txt` file and per-table CSV files.
`table-ordering.txt` lists table names (one per line) in load order; each table is stored in
`<table>.csv`, with column headers in the first line:

```text
datasets/users/
    table-ordering.txt
    users.csv
```

```csv
id,name,email
1,Alice,
2,Bob,null
```

The value `null` sets SQL `NULL`; an empty cell is an empty string. The table name comes from the
file name; use `<dbUnitPath format="csv">datasets/users</dbUnitPath>` for the directory.

### xls

An Excel workbook: sheets are tables, and the first row of a sheet contains column headers. The
format requires Apache POI on the classpath; without it loading `xls` fails with an error.

### Custom format

A custom format is added by a Spring bean implementing `DatasetReader`:

```java
@Bean
DatasetReader myDatasetReader() {
    return new DatasetReader() {
        @Override
        public String getFormat() {
            return "myFormat";
        }

        @Override
        public IDataSet read(Resource resource) throws DataSetException, IOException {
            ...
        }
    };
}
```

Use the format by name in a test:

```xml
<dbUnitPath format="myFormat">db-data.my</dbUnitPath>
```

Format names are matched case-insensitively. A name that matches a built-in or another custom format
fails on startup.

### Column Values

Column values in all formats are written as PostgreSQL literals:

```xml
<dataset>
    <!-- Array -->
    <advanced>
        <id>500</id>
        <tags>{tag_x,tag_y}</tags>
    </advanced>

    <!-- JSON -->
    <advanced>
        <id>501</id>
        <data>{"version": 5, "active": true}</data>
    </advanced>

    <!-- hstore -->
    <datatypes>
        <id>1</id>
        <hs>"k1"=>"v1, with comma", "k2"=>"a:b:c"</hs>
    </datatypes>

    <!-- timestamptz with an explicit offset -->
    <datatypes>
        <id>2</id>
        <ts_tz>2026-01-01 10:15:30.123456+03:00</ts_tz>
    </datatypes>
</dataset>
```

Common notes:

* Arrays use PostgreSQL text literals such as `{a,b}` (a string in JSON/YAML). Elements may contain
  commas, quotes, and `NULL`.
* `json`/`jsonb` and `hstore` are passed as text and parsed by PostgreSQL. In JSON/YAML nested
  objects and arrays are automatically converted to JSON text.
* `bit`/`varbit` values are strings of `0` and `1`.
* A `timestamptz` without an offset is read in the JVM time zone; for `timestamptz` and `timetz`,
  specify the offset explicitly (`2026-01-01 10:15:30+03:00`, `10:15:30+03:00`): `timetz` without an
  offset cannot be loaded.
* Identity columns are usually omitted: PostgreSQL generates the value.
* The `hstore` extension is required for `hstore`.

## `<diff>`

`<diff>` describes the changes after the test. The `storage` attribute names the storage
(`storage="dataSource"`); inside are records: table rows. A record always has a single `key`
attribute, and the operation is the element tag: `insert`, `update` or `delete`.

Record fields are written in table column order (`CREATE TABLE` or `ALTER TABLE ... ADD COLUMN`),
not alphabetically.

The remaining rules are shared by all storages and are collected in
[Storage Changes](../Storage-Diff.md). PostgreSQL-specific rules: `hstore` is written with sorted keys
(PostgreSQL does not guarantee its field order), `json` in document order, and `jsonb` in the order
PostgreSQL returned it.

### Insert

An inserted row shows the complete row:

```xml
<diff storage="dataSource">
    <insert key="users/100">
        <id type="Integer">100</id>
        <name>Ivan</name>
        <email>ivan@example.com</email>
    </insert>
</diff>
```

### Update

An update shows only the changed columns:

```xml
<diff storage="dataSource">
    <update key="users/1">
        <name>Ivan Updated</name>
    </update>
</diff>
```

### Delete

A deleted row is written without a body, only the key:

```xml
<diff storage="dataSource">
    <delete key="users/1"/>
</diff>
```

Values of `json`/`jsonb`, `hstore` and composite types are maps: they are diffed by keys. Arrays are
written as a whole on any change. The same logic works at any depth: a changed field is a tag or
`update key`, an added one is `insert key`, a removed one is `delete key`.

### Row Keys

If the table has a primary key, the row key is `[schema.]table/value`:

```text
users/1
orders/42
billing.invoices/7
```

For a composite primary key, the values are comma-separated:

```text
orders/1,2
```

The table part of the key follows `defaultSchema`: a table from `defaultSchema` is written without the
schema (`users/1`), a table from another schema keeps the prefix (`billing.invoices/7`). Unqualified
names in configuration and fixtures resolve to `defaultSchema`; use `schema.table` to address a table
in another schema.

If there is no primary key, the row is identified by the first 16 hex characters of the SHA-256 hash
of the row content:

```text
nokey_data/20e4a4ea34a19357
```

In a table without a primary key, an update appears as a deleted old row and an added new row. Add a
primary key if such diffs are inconvenient.

The characters `/`, `,` and `%` inside key parts are escaped as `%2F`, `%2C` and `%25`, so a key is
always unambiguous.

### Multiple Test Parts

Inside one case, `<diff>` can be specified for every `<test type="Part">`. Each part's diff
is relative to the state after the previous part:

```xml
<test type="Case" name="Accumulated changes between parts">
    <init type="SqlStorageInit" name="dataSource">
        <tablesToClear>users</tablesToClear>
    </init>

    <test type="Part" name="Insert">
        <!-- ... -->
        <diff storage="dataSource">... added ...</diff>
    </test>

    <test type="Part" name="Update">
        <!-- ... -->
        <diff storage="dataSource">... changed ...</diff>
    </test>

    <test type="Part" name="Delete">
        <!-- ... -->
        <diff storage="dataSource">... deleted ...</diff>
    </test>
</test>
```

If the same row changes several times within one part, the diff shows the final state relative to the
start of the part. An insert followed by a deletion produces no diff entry.

### What Is Not Included

* Changes made by preparation (`SqlStorageSetup`, `<sql>` from `SqlStorageInit`, and dataset loading):
  the diff shows only changes made by the application.
* Columns with `ignore: true`.
* Nested fields listed in `excludedFields`.
* The module's technical tables.
* Changes that bypass PostgreSQL triggers (for example, under
  `session_replication_role = 'replica'` or with disabled triggers).

Column values and serde settings are described in [Types and Serde](Types-and-Serde.md).

---
[← Back to documentation](../README.md)
