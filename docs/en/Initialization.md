Test Initialization Subsystem Documentation
===========================================

Overview
--------

The test initialization subsystem provides a declarative mechanism for configuring the test environment
state before test execution. It allows you to define initialization actions in XML test files using the
`<init>` element, which are applied according to the test hierarchy (Container → Case → Part).

### Key Features

| Feature                   | Description                                                         |
|---------------------------|---------------------------------------------------------------------|
| Declarative configuration | Initialization is configured with `<init>` XML elements             |
| Hierarchical inheritance  | Settings are applied top-down through the test hierarchy            |
| State management          | Initialization state is kept and rolled back when the scope is left |
| Execution order           | Every initialization type has an execution order (`order`)          |

Basic Syntax
------------

The `<init>` element can be added inside any test (`Container`, `Case`, `Part`):

```xml
<test type="Container">
    <!-- Initialization at the container level -->
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>

    <test type="Case" name="test1">
        <!-- Inherits DateTimeInit from the parent + its own initialization -->
        <init type="SqlStorageInit" name="dataSource">
            <tablesToClear>users</tablesToClear>
        </init>
        <bean>userService</bean>
        <method>create</method>
    </test>
</test>

```

### The `applyTo` attribute (optional)

Limits the scope of an initialization:

| Value           | Action                                                                     |
|-----------------|----------------------------------------------------------------------------|
| Not set         | Applies to the declaring test and its whole subtree                        |
| `TestContainer` | Containers only                                                            |
| `TestCase`      | Test cases only                                                            |
| `TestPart`      | Test parts only                                                            |
| `TestLeaf`      | Every executable leaf: a standalone `Case` and every `Part`                |

**Example:**

```xml
<!-- Applied to every TestCase inside this container with one declaration -->
<test type="Container">
    <init type="DateTimeInit" applyTo="TestCase" dateTime="2025-01-01T00:00:00Z"/>

    <test type="Case" name="case1">
        <!-- DateTimeInit is applied automatically -->
    </test>
    <test type="Case" name="case2">
        <!-- DateTimeInit is applied automatically -->
    </test>
</test>

```

*** ** * ** ***

Initialization Types with Examples
----------------------------------

### 1. DateTimeInit --- Time control

**Purpose:** Setting a fixed time or shifting time for deterministic tests.
The initialization sets the time in `DateTimeService`. To make the application clocks
(`Clock`, `Instant`, `System.currentTimeMillis()`) see it, the test class must be annotated
with `@MockJavaTime`.

#### Examples

```xml
<!-- Absolute time for all tests in the container -->
<test type="Container">
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>

    <test type="Case" name="fixedTime">
        <bean>dateTimeService</bean>
        <method>now</method>
        <result type="ZonedDateTime">2025-01-01T00:00:00Z</result>
    </test>
</test>

```

```xml
<!-- Time progression in a multistep test -->
<test type="Case" name="multiStepScenario">
    <!-- Base time for the case -->
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>
    <!-- Shift by one minute for every Part -->
    <init type="DateTimeInit" applyTo="TestPart" addDuration="PT1M"/>

    <test type="Part" name="step1">
        <!-- Time: 2025-01-01T00:01:00Z -->
        <result type="ZonedDateTime">2025-01-01T00:01:00Z</result>
    </test>
    <test type="Part" name="step2">
        <!-- Time: 2025-01-01T00:02:00Z -->
        <result type="ZonedDateTime">2025-01-01T00:02:00Z</result>
    </test>
</test>

```

#### Attributes

| Attribute     | Description                                   | Example                  |
|---------------|-----------------------------------------------|--------------------------|
| `dateTime`    | Absolute time (ISO-8601)                      | `2025-01-01T00:00:00Z`   |
| `addDuration` | Duration to add (ISO-8601)                    | `PT1M`, `PT2H30M`, `P1D` |

Both attributes may be specified in the same `<init>`: the resulting time is `dateTime + addDuration`.
`dateTime` is a hard reset: it discards any `addDuration` accumulated before it in the same or an
enclosing scope. Therefore, declare `dateTime` before `addDuration` when both are separate `<init>` elements.

`addDuration` requires a base time. If no `dateTime` is defined in the current or an enclosing scope,
applying the initialization fails with an error. In practice this means every test file that uses
`DateTimeInit` should define an absolute `dateTime` in the root container.

Duration examples: `PT1M` --- 1 minute, `PT1H` --- 1 hour, `P1D` --- 1 day, `PT30S` --- 30 seconds.

*** ** * ** ***

### 2. SqlStorageSetup --- SQL storage setup

**Purpose:** Initial SQL database configuration: executing SQL scripts and loading datasets.

#### Examples

```xml
<!-- Basic setup with DBUnit -->
<init type="SqlStorageSetup" name="dataSource">
    <dbUnitPath>initializationData.xml</dbUnitPath>
</init>

```

```xml
<!-- Setup with SQL files -->
<init type="SqlStorageSetup" name="dataSource">
    <sqlFilePath>schema.sql</sqlFilePath>
    <sqlFilePath>test-data.sql</sqlFilePath>
    <dbUnitPath>users.xml</dbUnitPath>
</init>

```

```xml
<!-- Setup with inline SQL -->
<init type="SqlStorageSetup" name="dataSource">
    <sql>CREATE TABLE IF NOT EXISTS users (id INT PRIMARY KEY, name VARCHAR(100))</sql>
    <sql>INSERT INTO users VALUES (1, 'John')</sql>
    <dbUnitPath>users.xml</dbUnitPath>
</init>

```

#### Parameters

| Element       | Description                                                                                         |
|---------------|-----------------------------------------------------------------------------------------------------|
| `name`        | Storage name (required; the connection name from `connections`)                                     |
| `sqlFilePath` | SQL file paths on the classpath; executed in order                                                  |
| `sql`         | Inline SQL statements; executed after `sqlFilePath`                                                 |
| `dbUnitPath`  | Datasets: element text is a classpath path, `format` is the format (default `humanXml`); repeatable |

Built-in formats: `humanXml`, `flatXml`, `xml`, `yaml`, `json`, `csv`, `xls`.

Example with explicit formats:

```xml
<init type="SqlStorageSetup" name="dataSource">
    <dbUnitPath format="flatXml">db-data.xml</dbUnitPath>
    <dbUnitPath format="json">db-data.json</dbUnitPath>
    <dbUnitPath format="csv">datasets/users</dbUnitPath>
</init>
```

A custom dataset format is plugged in with a Spring bean implementing `DatasetReader`
(see [Datasets](postgresql/Data-and-Diff.md#custom-format)) and named in `format`.

`SqlStorageSetup` is an action that configures the schema and fixture, not a data state: it is not
rolled back or reapplied when the test file finishes. A dataset is only registered: its data reaches
a table through `SqlStorageInit`.

*** ** * ** ***

### 3. SqlStorageInit --- Table initialization

**Purpose:** Clearing and loading table data before a specific test.

#### Examples

```xml
<!-- Clear specific tables -->
<init type="SqlStorageInit" name="dataSource">
    <tablesToClear>t1,t2</tablesToClear>
</init>

```

```xml
<!-- Load all tables from DBUnit -->
<init type="SqlStorageInit" name="dataSource" loadAllTables="true"/>

```

```xml
<!-- Clear and load specific tables -->
<init type="SqlStorageInit" name="dataSource">
    <tablesToClear>t1</tablesToClear>
    <tablesToLoad>t1</tablesToLoad>
</init>

```

```xml
<!-- Execute SQL statements -->
<init type="SqlStorageInit" name="dataSource">
    <sql>update t1 set column = 1</sql>
</init>

```

#### Parameters

| Attribute       | Description                                                       |
|-----------------|-------------------------------------------------------------------|
| `name`          | Storage name (required; the connection name from `connections`)   |
| `tablesToClear` | Comma-separated tables to clear (their data is deleted)           |
| `tablesToLoad`  | Comma-separated tables to load from the `SqlStorageSetup` dataset |
| `loadAllTables` | `true` --- load all tables from the dataset                       |
| `sql`           | SQL statements to execute (after clearing and loading)            |

`SqlStorageInit` manages only the listed tables: tables absent from `tablesToClear`/`tablesToLoad` stay
as they are. Without `tablesToLoad` and `loadAllTables="true"` no dataset data is loaded.

#### Execution Order

1. Clear the tables from `tablesToClear`;
2. Load the tables from `tablesToLoad` or all tables when `loadAllTables="true"`;
3. Execute `<sql>`;
4. Advance the revisions of the changed tables; `OnTableChangeInit` synchronizes their caches later.

#### State History and Rollback

Every initialization defines a target storage state: table statuses (`LOADED`/`CLEARED`), `<sql>`
blocks and the mutations the system under test produces during the test. Tables touched by a `<sql>`
block are not parsed from the statement text --- the database change journal defines them.

Before every test the framework compares the current storage state with the target state and plans a
transition. The common history is kept, and the tail is rolled back or reset:

* a mutation shared by several tables is kept only when it is common to all of them; otherwise every
  table it touches is rolled back to before the mutation and the mutation is applied once;
* a rollback **never crosses a table status change**: a table that had a `LOAD`/`CLEAR` applied after
  the common prefix is not rolled back row by row, but reloaded or cleared instead;
* the plan contains only commands that really change data: an empty revert does not invalidate a table.

Applying a transition has four ordered phases:

1. rollback of the old tail and clearing of the reset tables;
2. DBUnit load of the target fixtures;
3. sequence restart;
4. target SQL mutations.

For the PostgreSQL trigger-based storage the rollback uses the prebuilt commands of the mutations: as
long as reverting is cheaper than reloading the fixture the commands are executed; otherwise, when the
change cannot be reverted or the tail crossed a `LOAD`/`CLEAR` boundary, the table is reloaded from the
dataset or cleared. The revert commands are built per kind of change (records are squashed per primary
key), so their number does not depend on the number of records. Generated columns do not force a
reload: the framework skips `GENERATED ALWAYS AS (...) STORED` columns in the inverse
`INSERT`/`UPDATE` (PostgreSQL recomputes them itself) and restores `GENERATED ALWAYS AS IDENTITY`
values with `OVERRIDING SYSTEM VALUE`.

When the root test is left, the storage default state is applied: tables that are still loaded after
the last test (including inherited `SqlStorageInit` declarations) are cleared, and the changes made by
the system under test are rolled back or reset. Tables that are already cleared are left untouched.

#### Table cache synchronization

The application cache is modelled through monotonic table revisions. For every table the framework
keeps two revisions: the database revision advanced by a change made by the framework (`LOAD`/`CLEAR`,
a `<sql>` mutation, a non-empty rollback or `clearTables`) and the revision acknowledged by the
application cache. While the database revision is greater, the cache is considered stale. An
`OnTableChangeInit` (see below) holds the action set for the tables of a storage. On every executable
leaf, after the actions are applied (`order = 11000`), the `StaleTableSync` step (`order = 12000`)
invokes the configured action for every stale table --- **a bean method call only, no database I/O**
--- and acknowledges its revision.

Mutations produced by the system under test are recorded in the change journal (together with their
revert commands) but do not advance the database revision: the SUT tracks its own changes. This also
means that such a mutation does not acknowledge an earlier framework change, so a stale cache stays
stale until an action really synchronises it. If a later test rolls the SUT changes back, that
rollback is a framework change and the action is invoked.

*** ** * ** ***

### 4. OnTableChangeInit --- Table cache synchronization

**Purpose:** stores a state with a set of actions for the tables of a SQL storage. On every executable
leaf, for the tables whose database revision is newer than the acknowledged cache revision, the
configured bean methods are invoked. When no table is stale, nothing is invoked.

#### Examples

```xml
<!-- Declare once on a container: actions apply to every Case and Part in its subtree -->
<init type="OnTableChangeInit" name="dataSource">
    <onTableChange tableName="users" bean="cacheService" method="reloadUsers"/>
    <onTableChange tableName="orders" bean="cacheService" method="reloadOrders"/>
</init>

```

```xml
<!-- Cancel the inherited actions for a single test -->
<init type="OnTableChangeInit" name="dataSource"/>

```

#### Parameters

| Attribute/Element | Description                                                                                                          |
|-------------------|----------------------------------------------------------------------------------------------------------------------|
| `name`            | Storage name (required; the connection name from `connections`)                                                      |
| `applyTo`         | Scope of the state (`TestContainer`/`TestCase`/`TestPart`/`TestLeaf`)                                                |
| `onTableChange`   | `tableName` + `bean` + `method` (like in `<before>`, `<arg>` is supported); an empty list disables inherited actions |

#### Scope and cancellation

The state is inherited down the tree. A more specific declaration replaces the inherited one
**for its own storage** (`name`): the `onTableChange` list is replaced as a whole, so an
`OnTableChangeInit` with an empty list disables the actions for its subtree. Different storages do
not clash --- each is overridden by its own `name`.

Without `applyTo`, the declaration is attached to the test that declares it: on a container it
applies to the whole subtree, and an empty `<init type="OnTableChangeInit"/>` in a `Part` lasts
until the end of its `Case`. If a root declaration uses `applyTo="TestLeaf"`, an override that must
apply to all nested leaves also has to use `applyTo="TestLeaf"` --- otherwise the root rule is read
again on the leaves and overrides the inner state.

`OnTableChangeInitSetup` (`order = 11000`) only stores the effective action list on the storage.
Synchronization is performed by `StaleTableSync` (`order = 12000`) on every executable leaf inside
`StubAnswer.enable(...)`, after `SqlStorageInit` and `<before>` hooks. Actions are invoked only for
tables whose cache is stale (see "Table cache synchronization"); a table revision is acknowledged
only after its action succeeds. `SqlStorageSetup.init()` does not reset the actions.

> **Limitation.** Two operations on the same table in one test --- first with an action, then without ---
> cannot be expressed: synchronization runs once per leaf after all initializations. For that rare
> case use two `<test type="Part">`.

*** ** * ** ***

### 5. `<before>` and `<after>` --- Declarative lifecycle hooks

**Purpose:** invoking Spring bean methods at fixed points of the test lifecycle without keeping
state and without rollback.

```xml
<test type="Container">
    <!-- Once when this container is entered (at the root: once per test run) -->
    <before bean="seedService" method="initOnce"/>

    <!-- Before every TestCase in the subtree -->
    <before applyTo="TestCase" bean="instrumentRepo" method="reload"/>
    <before applyTo="TestCase" bean="bean1" method="initWithArgs">
        <arg>hello</arg>
        <arg type="Integer">7</arg>
    </before>

    <!-- Before/after every executable leaf (standalone Case or each Part) -->
    <before applyTo="TestLeaf" bean="captureService" method="reset"/>
    <after applyTo="TestLeaf" bean="authSession" method="clear"/>

    <!-- Once when the container is left -->
    <after bean="cleanupService" method="finish"/>
</test>
```

* `<before>` and `<after>` are a flat `BeanMethodCall`: attributes `bean`, `method` and optional
  `applyTo`; arguments are repeated `<arg>` elements (`type` and `xsi:nil` are supported).
* Without `applyTo` the hook runs exactly once for the `<test>` it is declared in: at the root --- once
  per run, on a container --- once when it is entered/left, on a `Case` with parts --- before the first
  active `Part` and after the last one, on a `Part` --- before/after that part.
* `applyTo` values: `TestCase`, `TestPart`, `TestLeaf`. For `TestCase` the hook runs before every case
  in the subtree (not between parts of one case), for `TestPart` --- before every `Part`, for
  `TestLeaf` --- before every executable leaf (a standalone `Case` and every `Part`).
* Order of `<before>` on a leaf: one-time hooks top-down (`Root → Container → Case → Part`), then
  active `TestCase`, then `TestPart`, then `TestLeaf` (outer to inner within each level, declaration
  order within a node; duplicates are not deduplicated). All `<before>` hooks run inside
  `StubAnswer.enable(...)` at `order = 10000` (after state initializations and before
  `OnTableChangeInit`).
* Order of `<after>` on leaving a node: steps run in reverse order of `steps`, so steps with larger
  `order` are cleaned up first (`StaleTableSync` `12000`, `OnTableChangeInit` `11000`), then
  `<after>` hooks at `order = 10000`, then setups with smaller `order`. Inside the hooks: own hooks
  without `applyTo`, then active `applyTo` rules in reverse order (`TestLeaf → TestPart → TestCase`,
  inner node to outer node, declaration order within a node). `<after>` runs outside
  `StubAnswer.enable(...)` and before state rollback of setups with smaller `order`.
* Every `<after>` runs through the shared `Failure`: a failing test or hook does not prevent other
  hooks, `AfterTest` beans, state rollback and cleanup; later errors are attached as `suppressed`.
* Disabled nodes do not run hooks. When an initialization fails before `order = 10000`, one-time
  `<before>` hooks that have not run yet are cleared and do not leak to the next case. When the
  root is left, every queue and stack of the hook engine is cleared.

*** ** * ** ***

### 6. BeanPropertyInit --- Declarative bean property setup

**Purpose:** sets fields and JavaBean properties of Spring beans for the time of a test with
**automatic rollback**.
**Important:** unlike `<before>` hooks, this is **state**: the original value is captured before the
first modification and written back when the declaration leaves the scope (case or container).

#### Examples

```xml
<!-- One bean: the name is given on the <init> level -->
<init type="BeanPropertyInit" bean="candleJobFactory">
    <property name="startUpHistoryAmount" type="PeriodDuration">PT0M</property>
    <property name="dynamicCandlesFlag" type="Boolean">true</property>
</init>

```

```xml
<!-- Several beans: the name is given on every <property> -->
<init type="BeanPropertyInit">
    <property bean="candleIteratorFactory" name="dynamicCandlesFlag" type="Boolean">true</property>
    <property bean="candleJobFactory" name="startUpHistoryAmount" type="PeriodDuration">PT0M</property>
</init>

```

```xml
<!-- Null value: an empty element (xsi:nil would nullify the <property> itself) -->
<init type="BeanPropertyInit" bean="myService">
    <property name="optionalRule"/>
</init>

```

```xml
<!-- Collection: items are nested into the property body -->
<init type="BeanPropertyInit" bean="myService">
    <property name="allowedCurrencies" type="ArrayList">
        <value>RUB</value>
        <value>USD</value>
    </property>
</init>

```

#### Parameters

| Attribute | Description                                                   |
|-----------|---------------------------------------------------------------|
| `bean`    | Default Spring bean name for all nested `<property>` elements |
| `name`    | Alias for `bean` (does not override an explicitly set `bean`) |
| `applyTo` | Scope: `TestCase`, `TestPart`                                 |

| `<property>` attribute | Description                                       |
|------------------------|---------------------------------------------------|
| `bean`                 | Bean name (overrides the `bean` of `<init>`)      |
| `name`                 | Field name or JavaBean property name              |
| `type`                 | Type of the value (as for any other test element) |

**Rules:**

* The value is read through a getter / `is`-getter, then through a private field; it is written through
  a setter, then through a field. The value is converted to the setter type (an incompatible type for
  a primitive is an error).
* `null` is written as is. A primitive field or setter cannot hold it, so such a declaration fails with
  an error.
* The baseline is captured once, before the first modification, and kept for the whole life of the
  Spring context.
* A nested declaration overrides the inherited value until it leaves its scope: after a case the value
  returns to the value of the container, after the container to the original Spring value.
* As with `DateTimeInit`, `TestPart`-level changes **accumulate** inside a case: they are reverted when
  the case ends, not between parts.
* The property must be readable (getter or field), otherwise the original value cannot be captured and
  an error is raised.
* The setup applies to Spring beans; for AOP proxies the property is read and written on the target
  object.
* In XML the `type` attribute names the type of the unwrapped value.

*** ** * ** ***

### 7. KeyValueStorageInit --- Key-value storage initialization

**Purpose:** declarative initialization of key-value storages (Redis, in-memory cache, ZooKeeper).

A declaration describes the **complete content** of the storage, like `S3StorageInit`:

* a container or `Case` --- entries absent from the declaration are removed and the declared `map` is loaded;
* a `Part` --- only new or changed entries of the part are added, previous changes are kept;
* an empty declaration (`<init .../>` without `map`) declares the storage empty.

On a repeated full apply only new or changed declared entries and the entries changed by the application
since the previous apply are sent; unchanged declared keys are not rewritten. Keys with TTL are always
rewritten so the TTL is reset.

#### Examples

```xml
<!-- Declare the complete storage content -->
<init type="KeyValueStorageInit" name="redisCache">
    <map type="LinkedHashMapStringObject">
        <entry key="user_123">John Doe</entry>
        <entry key="config_timeout" type="Integer">5000</entry>
        <entry key="feature_enabled" type="Boolean">true</entry>
    </map>
</init>

```

```xml
<!-- Declare the storage empty -->
<init type="KeyValueStorageInit" name="redisCache"/>

```

```xml
<!-- In a Part add or change only its own entries -->
<test type="Part" name="Add a setting">
    <init type="KeyValueStorageInit" name="redisCache">
        <map type="LinkedHashMapStringObject">
            <entry key="feature_enabled" type="Boolean">true</entry>
        </map>
    </init>
</test>

```

#### Parameters

| Attribute | Description                                                                 |
|-----------|-----------------------------------------------------------------------------|
| `name`    | Storage name (required; the connection name, e.g. from Redis `connections`) |
| `map`     | Complete content of the storage                                             |

#### Key format in map

⚠️ **Important:** keys with a colon (for example `user:123`) **cannot** be used directly as an XML tag
name --- it is reserved for namespaces. Use `LinkedHashMapStringObject` with the `key` attribute:

```xml
<!-- ✅ Correct: LinkedHashMapStringObject with the key attribute -->
<init type="KeyValueStorageInit" name="redisCache">
    <map type="LinkedHashMapStringObject">
        <entry key="user:123">John Doe</entry>
        <entry key="user:456">Jane Doe</entry>
        <entry key="config:timeout" type="Integer">5000</entry>
        <entry key="session:abc123">active</entry>
    </map>
</init>

<!-- ❌ Error: a colon in the tag name -->
<init type="KeyValueStorageInit" name="redisCache">
    <map>
        <user:123>John Doe</user:123>
    </map>
</init>

```

**Why `LinkedHashMapStringObject`:**

| Problem                                                   | Solution                                                                   |
|-----------------------------------------------------------|----------------------------------------------------------------------------|
| Redis keys contain a colon (`user:123`, `config:timeout`) | The `key="user:123"` attribute allows any characters                       |
| Key order matters for tests                               | `LinkedHashMap` keeps insertion order                                      |
| Values have different types                               | The `type` attribute names the value type (`Integer`, `Boolean`, `String`) |

**Value types:**

* Types are capitalized: `String`, `Integer`, `Boolean`
* `type="String"` may be omitted --- a string is the default type

*** ** * ** ***

### 8. LocaleInit --- JVM locale control

**Purpose:** setting the default JVM locale for the scope of the declaration. The original
`Locale.Category.DISPLAY` and `Locale.Category.FORMAT` values are captured before the first
modification and restored when the declaration leaves its scope. A declaration in the root container
is also restored when the whole test file finishes, so it does not affect the next test classes running
in the same JVM.

> `LocaleInit` is applied before a test starts, not when the Spring context is created. If the
> application reads the locale while its beans are initializing, or a library caches locale-dependent
> resources (for example, a JDBC driver error bundle), set the locale at startup as well
> (`user.language`/`user.country` system properties or a static initializer).

#### Examples

```xml
<!-- Both categories for the whole file -->
<test type="Container">
    <init type="LocaleInit" locale="en-US"/>
</test>

<!-- Different locales for display and formatting -->
<init type="LocaleInit" display="ru-RU" format="en-US"/>
```

#### Parameters

| Attribute | Description                                                  |
|-----------|--------------------------------------------------------------|
| `locale`  | Locale for both categories --- `DISPLAY` and `FORMAT`        |
| `display` | Only `Locale.Category.DISPLAY`; overrides `locale`           |
| `format`  | Only `Locale.Category.FORMAT`; overrides `locale`            |

A value can be a BCP-47 language tag (`en-US`, `zh-Hant-TW`), a locale in the JDK form
(`ru_RU`, `en_US_POSIX`), or `ROOT`. `Locale.getDefault()` returns the formatting locale, so
`locale` and `format` affect it; `display` affects only
`Locale.getDefault(Locale.Category.DISPLAY)`.

#### Inheritance and Rollback

The initialization keeps state and follows the same rules as `DateTimeInit`: a declaration in a
container applies to the whole subtree, a declaration in a case applies to all its parts, and a
declaration in a part accumulates inside the case. A nested declaration overrides only the
categories it specifies: `locale` overrides both, `display` and `format` override their own
category. A category that is not configured in the current or an enclosing scope is restored to
the value captured before the first modification.

### Stub Reset

There is no separate initialization for stub reset: call counters of `StubCall` (the result sequence and
argument-change queues) and counters of `WebStubCall` responses are reset automatically at the start of
every `Case`.

* All `Part` elements of one `Case` continue the same result sequence and `<argChange>` queues.
* The next `Case` starts from the first result and the first entry of every `<argChange>` queue again,
  even if the first `Part` of the previous case was disabled.
* Stubs of the case, its parts, and all parent containers are reset.
* If several steps must share a result sequence, define them as `Part` elements of one `Case`.

*** ** * ** ***

Execution Order and Initialization Lifecycle
--------------------------------------------

| Order     | Initialization Type              | Description                                                     |
|-----------|----------------------------------|-----------------------------------------------------------------|
| **0**     | `DateTimeInit`                   | Time is set first                                               |
| **0**     | `LocaleInit`                     | The JVM locale is set together with time                        |
| **1000**  | `BeanPropertyInit`               | Bean properties (before the DB and method calls)                |
| **2000**  | `SqlStorageSetup`                | Database schema and data setup                                  |
| **3000**  | `SqlStorageInit`                 | Table resolution, data loading                                  |
| **4000**  | `KeyValueStorageInit`            | Key-value storage initialization                                |
| **4000**  | `S3StorageInit`                  | S3 storage initialization                                       |
| **4000**  | `SseConnect`, `WebSocketConnect` | Opening/closing streaming connections                           |
| **10000** | `<before>` / `<after>`           | Bean method calls (after data preparation; `after` --- on exit) |
| **11000** | `OnTableChangeInit`              | Storing/clearing table actions in the state                     |
| **12000** | `StaleTableSync`                 | Synchronizing stale table caches on a leaf (`StubAnswer`)       |

**Important:** smaller `order` values run earlier.

```text
┌─────────────────────────────────────────────────────────────┐
│              TestExecutor.before(test)                      │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────┐
│         InitializationService.beforeTest(test)              │
│  ├── For every InitSetup (in order):                        │
│  │   ├── add(test) --- add the test to the builder           │
│  │   ├── add(init) --- add the initialization from the test  │
│  │   └── build(test) --- build and apply the state           │
│  ├── 11000: OnTableChangeInitSetup --- update actions        │
│  └── 12000: StaleTableSync --- synchronize stale tables      │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────┐
│              TestExecutor.runTest()                         │
│  (Test execution: bean/method or inboundMessage)            │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────┐
│              TestExecutor.after(test)                       │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────┐
│         InitializationService.afterTest(test)               │
│  └── steps in reverse order:                                │
│      ├── 12000: StaleTableSync --- after is empty            │
│      ├── 11000: OnTableChangeInitSetup --- clear state       │
│      ├── 10000: TestHookRunner --- run <after> hooks         │
│      └── setups --- remove their inits and state             │
│          (for the root: apply(defaultState) and clear)       │
└─────────────────────────────────────────────────────────────┘
```

*** ** * ** ***

Inheritance and Scope (`applyTo`)
---------------------------------

### Inheritance Model

Initialization settings apply **top-down** through the test hierarchy. A declaration without `applyTo`
belongs to the test it is written in and applies to that test and its whole subtree until the test is
left:

* in a `Container` --- to all nested `Container`, `Case` and `Part` elements;
* in a `Case` --- to all its `Part` elements;
* in a `Part` --- accumulates until the end of the case and does not leak to the next `Case`.

```xml
<test type="Container" name="module">
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>
    <before applyTo="TestCase" bean="setupService" method="init"/>

    <test type="Case" name="case1">
        <!-- Inherits DateTimeInit and <before applyTo="TestCase"> from the parent -->
        <init type="SqlStorageInit" name="dataSource">
            <tablesToClear>t1</tablesToClear>
        </init>
    </test>

    <test type="Case" name="case2">
        <!-- Inherits DateTimeInit and <before applyTo="TestCase"> from the parent -->
        <!-- Does not inherit SqlStorageInit from case1 -->
    </test>
</test>

```

### `applyTo` Scope

`applyTo` extends a declaration to the nodes of the selected level in the whole subtree of the declaring test:

| `applyTo` Value   | Applied to                                                      |
|-------------------|-----------------------------------------------------------------|
| Not set           | The declaring test and its whole subtree                        |
| `TestContainer`   | Containers only                                                 |
| `TestCase`        | Test cases only (not between parts of one case)                 |
| `TestPart`        | Test parts                                                      |
| `TestLeaf`        | Every executable leaf (a standalone `Case` and every `Part`)    |

**Example: mass application:**

```xml
<!-- Applied to every TestCase inside this container with one declaration -->
<test type="Container">
    <init type="DateTimeInit" applyTo="TestCase" dateTime="2025-01-01T00:00:00Z"/>

    <test type="Case" name="case1">
        <!-- DateTimeInit is applied -->
    </test>

    <test type="Case" name="case2">
        <!-- DateTimeInit is applied -->
        <test type="Part" name="step1">
            <!-- DateTimeInit is NOT applied (applyTo="TestCase") -->
        </test>
    </test>
</test>

```

*** ** * ** ***

State Management
----------------

### Merging States

When several initializations apply to one test, their states are combined; a more nested declaration
overrides the inherited one.

| Initialization Type   | Merge rules                                                                                        |
|-----------------------|----------------------------------------------------------------------------------------------------|
| `DateTimeInit`        | `dateTime` sets the base and discards the accumulated `addDuration`; `addDuration` is summed       |
| `LocaleInit`          | Only the specified categories are overridden (`locale` --- both, `display`/`format` --- their own) |
| `BeanPropertyInit`    | Only the listed properties are overridden                                                          |
| `SqlStorageInit`      | Table states and SQL mutations are combined                                                        |
| `KeyValueStorageInit` | An empty declaration clears the storage, a non-empty one overrides the listed keys                 |
| `OnTableChangeInit`   | The action list is replaced as a whole for its own storage                                         |

### Comparing States

Before applying, the new state is compared with the current one, and only changes are applied.
For example, `BeanPropertyInit` writes a property only when the value changed, and an empty table
rollback does not invalidate the cache (see "State History and Rollback").

*** ** * ** ***

Complex Configuration Examples
------------------------------

### Example 1: Complete test environment setup

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <!-- Global settings for all tests -->
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>

    <init type="SqlStorageSetup" name="dataSource">
        <sqlFilePath>schema.sql</sqlFilePath>
        <dbUnitPath>initializationData.xml</dbUnitPath>
    </init>
    <init type="OnTableChangeInit" name="dataSource" applyTo="TestCase">
        <onTableChange tableName="users" bean="userService" method="reloadUsers"/>
    </init>

    <test type="Case" name="createUser">
        <!-- Settings for this case only -->
        <init type="SqlStorageInit" name="dataSource">
            <tablesToClear>users</tablesToClear>
            <tablesToLoad>users</tablesToLoad>
        </init>

        <bean>userService</bean>
        <method>createUser</method>
        <arg type="String">John</arg>
        <result type="User">
            <id>1</id>
            <name>John</name>
        </result>
    </test>

    <test type="Case" name="deleteUser">
        <!-- Inherits DateTimeInit and SqlStorageSetup from the parent -->
        <init type="SqlStorageInit" name="dataSource">
            <tablesToClear>users</tablesToClear>
        </init>

        <bean>userService</bean>
        <method>deleteUser</method>
        <arg type="Integer">1</arg>
        <result>ok</result>
    </test>
</test>

```

### Example 2: Multistep test with initialization

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <test type="Case" name="fullOrderCycle">
        <!-- Initialization is applied once before all Parts -->
        <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>
        <init type="SqlStorageInit" name="dataSource">
            <tablesToClear>orders,payments</tablesToClear>
            <tablesToLoad>orders</tablesToLoad>
        </init>

        <!-- Step 1: create an order -->
        <test type="Part" name="create">
            <bean>orderService</bean>
            <method>create</method>
            <result type="Order">
                <id>1</id>
                <status>CREATED</status>
            </result>
        </test>

        <!-- Step 2: pay (sees the result of step 1) -->
        <test type="Part" name="pay">
            <init type="DateTimeInit" addDuration="PT1M"/>
            <bean>paymentService</bean>
            <method>pay</method>
            <arg type="Integer">1</arg>
            <result>ok</result>
        </test>

        <!-- Step 3: ship (sees the results of steps 1-2) -->
        <test type="Part" name="ship">
            <init type="DateTimeInit" addDuration="PT30M"/>
            <bean>deliveryService</bean>
            <method>ship</method>
            <arg type="Integer">1</arg>
            <result>ok</result>
        </test>
    </test>
</test>

```

### Example 3: Automatic stub reset between tests

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <!-- Shared stubs for all tests -->
    <stubCall name="idGenerator" method="generate">
        <result type="String">ID-001</result>
        <result type="String">ID-002</result>
    </stubCall>

    <test type="Case" name="test1">
        <!-- The first call returns ID-001: the counter is reset at the start of the Case -->
        <bean>orderService</bean>
        <method>create</method>
        <result type="Order">
            <id>ID-001</id>
        </result>
    </test>

    <test type="Case" name="test2">
        <!-- The first call returns ID-001 again -->
        <bean>orderService</bean>
        <method>create</method>
        <result type="Order">
            <id>ID-001</id>
        </result>
    </test>
</test>

```

*** ** * ** ***

Troubleshooting
---------------

### Initialization Not Applied

**Cause:** the storage or bean name does not match.
**Solution:**

```xml
<!-- ✅ Correct: the name matches the connection from connections -->
<init type="SqlStorageInit" name="dataSource"/>

<!-- ❌ Error: TestDataStorage 'wrongName' not found -->
<init type="SqlStorageInit" name="wrongName"/>

```

### Conflicting initializations

**Cause:** several initializations with contradictory settings.
**Solution:**

```xml
<!-- ✅ Correct: explicit override in the child test -->
<test type="Container">
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>
    <test type="Case" name="case">
        <init type="DateTimeInit" dateTime="2025-02-02T00:00:00Z"/>
    </test>
</test>

```

### Table Change Actions Not Triggered

**Cause:** an incorrect `tableName` in `<onTableChange>`, no `OnTableChangeInit` in scope, or an
overlapping `OnTableChangeInit` with an empty list.
**Solution:** verify table names match the database schema exactly and that an `OnTableChangeInit` is
visible in the current test. When actions are intentionally disabled with an empty `OnTableChangeInit`
they are deferred: the affected tables stay stale and their actions fire on the next test where the
initialization is active again.

```xml
<!-- ✅ Correct: the table name matches the database -->
<onTableChange tableName="users" bean="userService" method="reloadUsers"/>

<!-- ❌ Error: the table name does not match -->
<onTableChange tableName="User" bean="userService" method="reloadUsers"/>

```

### Initialization declared in a foreign subtree

**Cause:** the initialization is declared in the wrong test: its action is limited to the subtree of
the declaring test, and a separate `Case` or a neighbouring container does not inherit it.
**Solution:** move the declaration to a common parent `Container` or set `applyTo` to the required
level.

```xml
<!-- ✅ Correct: a declaration in a common container applies to both cases -->
<test type="Container">
    <init type="LocaleInit" locale="en-US"/>

    <test type="Case" name="case1"/>
    <test type="Case" name="case2"/>
</test>

```

*** ** * ** ***

Recommendations
---------------

1. **Keep common settings on the container level** --- `DateTimeInit` and `SqlStorageSetup` can be declared
   in a parent `Container` for reuse.
2. **Use `applyTo` for mass application** --- for example, `DateTimeInit` with `applyTo="TestCase"` applies
   to all cases in the container with one declaration.
3. **Remember that a declaration works only in its subtree** --- an `init` or `<before>`/`<after>` from one
   `Case` or container is not visible in a neighbouring one.
4. **Minimize the number of initializations** --- every initialization adds overhead, use only what is
   needed.
5. **Check storage names** --- `name` must match the connection name from `connections`; otherwise
   `TestDataStorage '<name>' not found`.
6. **Keep the execution order in mind** --- `order` is defined by the framework and is the same for all
   tests; initializations of the same type are applied in declaration order.
7. **Mind the `Case` boundary for stubs** --- the result sequence of a stub starts over at the beginning
   of every case; for several steps sharing one sequence use `Part` elements of one `Case`.
8. **Use `loadAllTables` only when necessary** --- loading all tables may slow the tests down.
9. **For complex keys in KeyValueStorageInit use `LinkedHashMapStringObject`** --- keys with a colon
   (`user:123`, `config:timeout`) require the special format through `entry key="..."`.
