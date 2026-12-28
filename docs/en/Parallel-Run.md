# Concurrent Test Class Execution

[Russian version](../ru/Parallel-Run.md)

## Rule

Several test classes with `@IntegrationTesting` running in one JVM is the normal mode, but they
must run **sequentially**: when a class finishes, the library removes its time mocking and
instrumentation, and the next class installs them again. Stubs live in their Spring context and
close when it closes.

**Running two or more library test classes concurrently in one JVM is not supported.** The library
does not detect concurrent execution, so a violation does not fail with a clear error: the
behaviour is undefined, tests may fail or, worse, pass on another class's state. This includes
enabling parallel class execution in JUnit Platform within one JVM (for example,
`junit.jupiter.execution.parallel.enabled=true` with the `concurrent` mode for classes).

## What happens when the rule is violated

Possible symptoms:

* `@MockJavaTime` stops working: `<diff>` and results show the real time instead of the time set
  by the test;
* stubs (`@StubBean`, `@StubConstruction`, `@StubStaticMethods`) of one class stop being recorded
  or apply to another class's calls;
* `<diff>` mismatches and comparison failures caused by data modified by a neighbour class or
  by lost initialization settings;
* `ConcurrentModificationException`, `NullPointerException` in data initialization, or mass test
  failures after a neighbour class finishes;
* a fixed port conflict on the embedded mock server (`Address already in use`) when two classes
  use the same port.

## Why

The key features of the library are JVM-wide by nature and cannot be separated for two
concurrently running classes:

* **Time mocking.** `@MockJavaTime` intercepts `Clock`, `Date` and `Calendar` across the whole
  JVM, and `System.currentTimeMillis()` in application classes only for the prefixes from
  `value()`. Application threads that have no idea which test they serve hit that interception.
  So two concurrent classes cannot have different time.
* **Static method and constructor stubs** are JVM-wide; call recording is enabled for the
  duration of a test regardless of the class.
* **Bytecode instrumentation** is installed for a specific class and removed when it finishes:
  one class's interception settings are incompatible with a neighbour's instrumentation, and
  removing one class reverts bytecode under a running neighbour.
* **The library's static state** (current class, stub configuration, method interception
  settings, timing collection) is shared per JVM.
* **Storages** (DB, Redis, Kafka, etc.) share the same data: classes share tables and keys, so
  even with perfectly isolated instrumentation their data would interfere.

Full concurrent execution in one JVM would require giving up time mocking, static stubs and
instrumentation — the key features of the library.

## How to run in parallel

Real parallel execution is possible only by **separating JVMs**: each class runs in its own
process, with its own time mocking, stubs, instrumentation and data. For example, with Maven
Surefire/Failsafe:

```
-DforkCount=2 -DreuseForks=false
```

Requirements for tests in a parallel run:

* **No fixed ports.** The embedded mock server and the application must use free ports (the
  embedded mock server defaults to port `0`, an ephemeral port), otherwise the processes collide
  on one port.
* **Data isolation.** Each fork needs its own containers, or its own schema and database. With
  shared containers, parallel classes overwrite each other's data.
* **PostgreSQL.** Each process has its own change journal, but the audit functions and triggers
  share names and are recreated when a test starts. So two parallel JVMs on one database overwrite
  each other's audit, and changes end up in another process's journal. Parallel PostgreSQL runs
  need separate databases: audit cannot be disabled in the current version.

## See also

* [Test Initialization](Initialization.md) — initialization scope and rollback after a test.
* [Time Mocking](MockJavaTime.md) — what is mocked and at what level.
* [Stubs](Stubs.md) — stub scope.

---
[← Back to home](README.md)
