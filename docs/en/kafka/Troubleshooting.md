Troubleshooting Common Kafka Test Issues
========================================

[Russian version](../../ru/kafka/Troubleshooting.md)

Error: `Kafka wait completion timeout. Unprocessed messages remaining on broker.`
--------------------------------------------------------------------------------

### Symptoms

A case fails with `Kafka wait completion timeout. Unprocessed messages remaining on broker.` The error
usually appears when the application does not have enough time to process messages.

### Cause 1: the application needs more time

The application processes messages in batches, calls an external service or replies with a delay.

**Fix:** increase `lag-polling-timeout-ms` (15000 ms by default):

```yaml
integration:
  testing:
    kafka:
      lag-polling-timeout-ms: 20000
```

### Cause 2: the consumer does not commit offsets

The application reads messages but does not acknowledge them (for example, auto-commit is disabled and
manual commit is not configured), or it deliberately skips a failed record without committing its
offset. The framework then still considers the messages unprocessed.

**Fix:** make the application commit the offset of the skipped record (for example,
`DefaultErrorHandler.setCommitRecovered(true)`) or force the commit from the test with a method hook.
Both options are described in [Error Scenarios and Uncommitted Offsets](Error-Handling.md).

### Cause 3: a message remained in an open transaction

The application sent a message inside a transaction but did not commit it. In `inflight = false`
(Admin API) the broker sees such messages as uncommitted: the end offset grows while no offset is
committed, so lag remains. In `inflight = true` (the default) a message of an open transaction is not
counted at all — no lag is awaited for it.

**Fix:** check the transaction logic in the application; for diagnostics, temporarily use
`@EnableTestKafka(inflight = false)` — the Admin API mode shows such messages as lag.

### Cause 4: the SUT has not started yet

The application starts its Kafka containers asynchronously, and at check time the SUT group does not
exist on the broker yet (or is rebalancing). When the groups are listed in
[`expected-groups`](Configuration.md#waiting-for-sut-readiness-expected-groups), the framework waits
for them up to `startup-stabilization-timeout-seconds` while waiting for completion after test
initialization, and then fails with
`Kafka wait completion timeout. expected consumer groups are not ready: ...`.

**Fix:** verify that the SUT containers actually start and increase
`startup-stabilization-timeout-seconds` if needed. In `inflight = false` mode, make sure
`expected-groups` lists only subscription-based groups: groups with manual `assign` appear as
`EMPTY` on the broker, and waiting for them will not complete. In `inflight = true` mode manual
`assign` is tracked, so such groups can be listed.

Serde resolution errors
-----------------------

`No adapter from [...]`, `Unknown serde provider [...]`,
`No converter for [...]`, `Field 'binaryEnvelope' ...`, config conflicts (`Both 'beanRef' and 'type' are set ...`) and
other serde errors are shared by all platforms; their causes and fixes are collected in the
[Serde overview](../serde/README.md#diagnostics).

In Kafka the error text additionally includes the path to the setting:

```text
Invalid serde config at connection[kafka1].topics[order-in].serializer.value: Both 'beanRef' and 'type' are set on the same serde config. ...
```

The full table of allowed combinations is in [Configuration](Configuration.md). If the `serializer`
references a class that cannot serialize messages, use a supported format or a custom record
serializer (see [Extensibility](Extensibility.md)).

Startup error: `Connection [...] must have bootstrap-servers configured or declare a container`
-----------------------------------------------------------------------

### Symptoms

The test context fails to start:

```text
Connection [kafka1] must have bootstrap-servers configured or declare a container
```

### Cause

The connection has no `bootstrap-servers`. The address is required — the framework cannot create
clients without it.

For an external connection (`container.enabled: false`) the error comes earlier — during the probe
before Spring starts, with a different message:

```text
Kafka connection 'kafka1' has no bootstrap-servers: set integration.testing.kafka.connections.kafka1.bootstrap-servers or declare a container
```

### Fix

Declare a container in `application.yml` and annotate the test with `@EnableTestKafka` — its address
is published automatically:

```yaml
integration:
  testing:
    kafka:
      connections:
        kafka1:
```

An empty `kafka1:` entry works only together with `@EnableTestKafka`: only such tests start the
container, and its address is published when they run. If the Kafka context is built without starting
the container (for example, `KafkaConfig` is imported without `@EnableTestKafka`), the address is not
published and the context build fails with the error above.

Or set an external address in `application.yml`:

```yaml
integration:
  testing:
    kafka:
      connections:
        kafka1:
          bootstrap-servers: kafka.example.com:9092
```

Kafka container does not start
------------------------------

### Symptoms

`${integration.testing.kafka.connections.kafka1.bootstrap-servers}` is not resolved, and the
container is missing from `docker ps`, although the connection is declared in `application-test.yml`
(and the `test` profile is active).

### Cause

Containers are started only for tests annotated with `@EnableTestKafka`. Declaring the connection
in `application.yml` is not enough: the configuration alone does not activate a container. Profile
files are read only when the profile is active (`spring.profiles.active=test` or
`@ActiveProfiles("test")`).

### Fix

Add `@EnableTestKafka` to the test class or to a meta-annotation it uses.

Error: `Kafka context is being built but no instrumentation plugins are active`
-------------------------------------------------------------------------------

### Symptoms

At test startup the context fails with a message mentioning `@Order on JunitExtension` and
`@IntegrationTesting`.

### Cause

The Kafka context is built before the framework's JUnit extension (`JunitExtension`) has activated
its plugins. Usually this means incompatible JUnit extension ordering: the context with `KafkaConfig`
is built before `JunitExtension.beforeAll`.

### Fix

Run the test through `@EnableTestKafka`; do not override the JUnit extension order manually. If the
application's clients are not available, use `@EnableTestKafka(inflight = false)` — a slower mode
that tracks lag through the Admin API.

Method is not called, although it is specified in the test
---------------------------------------------------------

### Symptoms

A case has both `<inboundMessage>` and `<bean>`/`<method>`. The test passes, but the application method
is not executed: for example, the expected `<outboundMessage>` or state change does not appear.

### Cause

A case is triggered either by a message or by a method call — these are mutually exclusive ways. If the
test has an `<inboundMessage>`, the framework only sends the message and ignores `<bean>`/`<method>`.

### Fix

Split the actions into separate cases or `Part`s: one test with `<inboundMessage>` for the Kafka message
and another test with `<bean>`/`<method>` for the method call. See
[Kafka Records](Records-and-Headers.md) for details.

A message does not show up in assertions
----------------------------------------

### Symptoms

`<outboundMessage>` does not find the expected message although the application sent it.

### Cause 1: the topic is excluded from capture

The topic or connection has `ignore: true`.

**Fix:** remove the flag for the topic you need to assert. Note that `ignore` does not affect sending
messages from the test — only capture.

### Cause 2: `ignore-inbound` kicked in

The message was sent by the test itself, not by the application, and is hidden by
`ignore-inbound: true` (the default behavior).

**Fix:** if you need the whole stream including what the test sent, add a "monitor" connection with
`ignoreInbound: false`.

### Cause 3: the topic expression did not match

A `topics` key is a regular expression with full matching. For example, `order-.*` matches
`order-created`, but `order` does not.

**Fix:** check the expression; remember that the first match wins and the result is cached. Do not
make expressions overlap.

Data cannot be deserialized
---------------------------

### Symptoms

The Diff shows a "raw" record (key/value as `byte[]` in Base64) and an `<exception>` with a Jackson error.

### Cause

The topic `deserializer` does not match the data format the application sends. For `json`/`xml`
without `target-class` the value is read into a `Map`/`List` instead of a DTO; `spring-json`/`spring-xml`
without type headers and without `target-class` fails with `No type information in headers and no default type provided`.

### Fix

Configure `deserializer` for the actual format (see [Serde](Serde.md)). If bad data is part of the
scenario under test, describe the error with `<exception>` (see
[Kafka Records](Records-and-Headers.md)).

Error: `Cannot determine Kafka startup mode for image ...`
-----------------------------------------------------------

### Symptoms

The container does not start, and the message contains
`Cannot determine Kafka startup mode for image`.

### Cause

`container.mode` is not set, and the image does not identify the architecture: a non-standard
image, the `latest` tag or a digest.

### Fix

Set the mode explicitly:

```yaml
integration:
  testing:
    kafka:
      connections:
        kafka1:
          container:
            mode: kraft
```

Allowed values: `zookeeper`, `kraft`, `custom`. `custom` means the user supplies the startup
command and environment.

Tests do not run without Docker
-------------------------------

### Symptoms

Kafka tests fail with Testcontainers errors, or the context does not start because the broker is
unavailable.

### Cause

The Kafka container is started through Testcontainers and requires a running Docker. The broker
address is published as `integration.testing.kafka.connections.<name>.bootstrap-servers` and is
substituted into `spring.kafka.bootstrap-servers` and the framework connections.

### Fix

Start Docker and make sure the container settings are in `application.yml` or
`application-<profile>.yml`, and the configuration uses the published
`integration.testing.kafka.connections.<name>.bootstrap-servers` instead of a hardcoded address.

---
[← Back to Home](../README.md)
