# Integration Testing Framework Documentation

[Russian Version](../ru/README.md)

A high-level framework for Spring Boot integration testing that allows you to define test scenarios declaratively in XML
with full control over the environment (Database, Time, Stubs, and Asynchrony).

## Core Features

* **Declarative Testing**: Define tests in external files without re-compiling Java code.
* **State Management**: Automatic "dirty table" tracking and intelligent SQL cleanup/reload.
* **Asynchrony Synchronization**: 5 built-in strategies to wait for background tasks (Wait-Completion).
* **Time Manipulation**: JVM-wide Java Time API mocking via `@MockJavaTime`; `System.currentTimeMillis()` in configured packages.
* **Advanced Stubbing**: Support for static methods, constructors, and recording real interactions.

## Documentation Sections

### Basics

* **[Migrating to 0.4.0](Migration.md)** — Move containers out of `bootstrap*.yml` and drop Spring Cloud.
* **[Quick Start](Quick-Start.md)** — Run your first test in 5 minutes.
* **[Test Hierarchy](Test-Hierarchy.md)** — Understanding Container, Case, and Part roles (bean/method or inboundMessage
  triggers).
* **[TestSetupModule Configuration](TestSetupModule.md)** — Type registration, aliases, and cloning setup.
* **[Test Initialization](Initialization.md)** — Environment setup: Time, DB, Caches, and Stubs.
* **[Storage Changes](Storage-Diff.md)** — `<diff>`, operations, keys and updating expectations.

### Serde

* **[Serde Overview](serde/README.md)** — Source selection, `target-class`/`object-mapper-ref`, core providers,
  settings inheritance, diagnostics.
* **[Binary Envelopes](serde/Binary-Envelopes.md)** — Envelope structure,
  tags `{CONTENT}`, `{LEN}`, `{VER}`, `{TS}`, `{CRC32}`, `{FIX}`, `{STR}`, examples for Redis,
  Kafka.
* **[Serde Extensibility](serde/Extensibility.md)** — Custom formats (`TestSerdeProviderFactory`), converter
  factories (`TestSerdeConverterFactory`),
  adapters (`TestSerdeAdapter`), decorators (`TestSerdeDecoratorFactory`), `BinarySegment` tags.

### Redis

* **[Redis Overview](redis/README.md)** — `@EnableTestRedis` setup, XML examples, data types.
* **[Data Types](redis/Data-Types.md)** — Initialization, `<diff>`, XML templates for Hash, List, Set, ZSet,
  Stream, HyperLogLog.
* **[Configuration](redis/Configuration.md)** — Connections, Deep Merge, Longest-Prefix Match,
  full `application-test.yml`.
* **[Push Messages](redis/Push-Messages.md)** — Capturing `PUBLISH`/`SPUBLISH` pushes,
  `<inboundMessage>`/`<outboundMessage>`, channel schemas, deduplication.
* **[TTL & Time Shift](redis/TTL-Time-Shift.md)** — Virtual time, hash-field TTL (Redis 7.4+), step-by-step scenario.
* **[Troubleshooting](redis/Troubleshooting.md)** — `Method not found`, `No handler`, `Redis Sync Timeout`,
  empty `<diff>`.
* **[Extensibility](redis/Extensibility.md)** — Custom codec/schema/data access, stream & event
  handlers, `TestSetupModule.addSubTypes()`.

### PostgreSQL

* **[PostgreSQL Overview](postgresql/README.md)** — `@EnableTestPostgreSQL` setup, quick start,
  data preparation, and automatic diff.
* **[Configuration](postgresql/Configuration.md)** — Connections, permissions, `columns`, `ignore`,
  `excludedFields`, and diff shape.
* **[Data and Diff](postgresql/Data-and-Diff.md)** — `SqlStorageSetup`, `SqlStorageInit`, DBUnit
  datasets, `<diff>`, and row keys.
* **[Types and Serde](postgresql/Types-and-Serde.md)** — PostgreSQL types in XML, arrays, JSON,
  composites, `hstore`, `bytea`, and custom converters.
* **[Troubleshooting](postgresql/Troubleshooting.md)** — Empty diff, permission, schema, conversion,
  and Testcontainers issues.

### S3

* **[S3 Overview](s3/README.md)** — `@EnableTestS3` setup, MinIO/Testcontainers, quick start and
  content formats.
* **[Configuration](s3/Configuration.md)** — Connections, containers and presets, buckets, key
  patterns and serde inheritance.
* **[Data and Diff](s3/Data-and-Diff.md)** — `S3StorageInit`, objects and buckets, `<diff>` and the
  data lifecycle.
* **[Serde and Content Types](s3/Serde-and-Content-Types.md)** — Format selection by Content-Type
  and extension, charset, `binary-envelope`.
* **[Extensibility](s3/Extensibility.md)** — Custom `SerdeCodec`, providers and adapters,
  `TestSetupModule`.
* **[Troubleshooting](s3/Troubleshooting.md)** — Docker, buckets, empty diff, charset and prefetch.

### ZooKeeper

* **[ZooKeeper Overview](zookeeper/README.md)** — `@EnableTestZookeeper` setup, container,
  declarative initialization and ephemeral nodes.
* **[Configuration](zookeeper/Configuration.md)** — Connections, container, `root-path`,
  path schemas and published properties.
* **[Data and Diff](zookeeper/Data-and-Diff.md)** — `ZookeeperNode`, full and additive apply,
  diff, serde, watches and lease scenarios.

### Kafka

* **[Kafka Overview](kafka/README.md)** — `@EnableTestKafka` setup, XML examples, sending and asserting messages.
* **[Configuration](kafka/Configuration.md)** — Connections, topics and regex patterns, serde settings,
  `ignore`/`ignore-inbound`, `excluded-fields`.
* **[Records & Headers](kafka/Records-and-Headers.md)** — `<inboundMessage>`/`<outboundMessage>`, headers,
  tombstones, deserialization errors.
* **[Serde in Kafka](kafka/Serde.md)** — Whole-record and per-part setup,
  `spring-json`/`spring-xml`, type-info headers; shared rules are in the [Serde overview](serde/README.md).
* **[In-Flight & Lag](kafka/In-Flight-and-Lag.md)** — Waiting for processing, two modes, timeouts, Cold Start,
  transactions.
* **[Troubleshooting](kafka/Troubleshooting.md)** — Wait timeouts, serde config errors, missing messages, Docker.
* **[Error Handling](kafka/Error-Handling.md)** — Uncommitted offsets, skipped failed messages, forcing a commit in
  tests.
* **[Extensibility](kafka/Extensibility.md)** — Custom serializers, deserializers and headers via
  `bean-ref`; custom formats are in [Serde Extensibility](serde/Extensibility.md).

### Web

* **[Web overview](web/README.md)** — `@EnableTestWeb`, HTTP/SSE/WebSocket mock servers,
  clients for the application under test, configuration and waiting.

### Tools & Integration

* **[IntelliJ IDEA Integration](IDEA-Plugin.md)** — Manage tests via the IDEA Plugin, Visual Diff tool, and
  Live Coding mode.
* **[Stubs in Integration Tests](Stubs.md)** — Using `@StubBean`, `@StubConstruction`, and `@StubStaticMethods`.
* **[Time Mocking](MockJavaTime.md)** — Deterministic time control with `@MockJavaTime`.
* **[Deterministic Collections](Deterministic-Collections.md)** — Ordered
  `Map.of`/`Set.of`/`HashMap`/`HashSet` and collectors via `@DeterministicCollections`.
* **[Concurrent Test Class Execution](Parallel-Run.md)** — Classes in one JVM run sequentially;
  parallel execution is only across separate JVMs.

### Advanced Features

* **[Expression DSL](Expression-DSL.md)** — `pointcut`, `when`, `await`, `size`: syntax and function reference.
* **[Wait-Completion System](wait-completion.md)** — Waiting for asynchronous work to finish.
* **[Diff Extensibility](Storage-Diff-Extensibility.md)** — Custom presenters and renderers for `<diff>`.
* **[Method Hooks](Method-Hooks.md)** — `@OnMethodEnter`/`@OnMethodExit`: observe and inject behavior into application
  methods.
* **[Hooks and Converters](Hooks-and-Converters.md)** — Extending behavior via `BeforeTest`, `AfterTest`,
  and `TestConverter`.
* **[JsonMapAsEntries Annotation](JsonMapAsEntries.md)** — Advanced collection mapping for XML.
* **[ResettableIterator Mechanism](ResettableIterator.md)** — Reusable iterators for logging and multiple assertions.

---
[← Back to Main](../../README.md)