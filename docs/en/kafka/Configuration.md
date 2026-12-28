Kafka Module Configuration: Parameter Reference
===============================================

[Russian version](../../ru/kafka/Configuration.md)

All Kafka settings live under the `integration.testing.kafka` prefix. Connection and topic settings
are usually kept in `application*.yml`. The container is started by the pre-Spring probe from the
local configuration; remote sources are not read during that pass. Containers start only for tests
annotated with `@EnableTestKafka`. The settings have three levels and are inherited from top to
bottom: global → connection → topic.

Configuration levels
--------------------

```text
integration.testing.kafka.*                          (global values)
        │
        ▼
integration.testing.kafka.connections.<name>.*        (connection settings)
        │
        ▼
...connections.<name>.topics.<regex>.*                (per-topic settings)
```

Every key in `connections` is a logical connection. The framework creates its own producer, sniffer
consumer and admin client for it. The application keeps using its own clients (for example, configured
through `spring.kafka.bootstrap-servers`).

### Inheritance rules

* `ignore` and `ignore-inbound` are primitives with defaults `false`/`true`, so they are not
  inherited: set them at the level where they are needed;
* other scalar values are overridden by the child level;
* sets (`excluded-fields`) are merged;
* `serializer` and `deserializer` are merged recursively: `type`/`bean-ref` from the parent and the
  child levels do not mix (two mutually exclusive ways to select the source), while `key`/`value`/
  `headers` are inherited and merged field by field;
* the `connections` and `topics` maps are not inherited — their keys are defined at their own level.

Complete parameter reference
----------------------------

### Global level (`integration.testing.kafka.*`)

| Parameter                               | Type            | Default  | Description                                                             |
|-----------------------------------------|-----------------|----------|-------------------------------------------------------------------------|
| `serializer`                            | Serde object    | `string` | default serialization of messages the test sends                        |
| `deserializer`                          | Serde object    | `string` | default deserialization of captured messages                            |
| `ignore`                                | boolean         | `false`  | exclude topics from sniffer capture                                     |
| `ignore-inbound`                        | boolean         | `true`   | hide messages sent by the test itself from assertions                   |
| `excluded-fields`                       | list of strings | not set  | fields excluded from message comparison                                 |
| `lag-polling-interval-ms`               | long            | `5`      | pause between lag checks, ms                                            |
| `lag-polling-timeout-ms`                | long            | `15000`  | total time to wait for lag to clear, ms                                 |
| `readiness-polling-interval-ms`         | long            | `100`    | pause between readiness checks of expected consumer groups, ms          |
| `startup-stabilization-timeout-seconds` | long            | `30`     | time to wait for SUT readiness (sniffer + groups) before lag polling, s |
| `connections`                           | map             | not set  | broker connections                                                      |

### Connection level (`integration.testing.kafka.connections.<NAME>.*`)

| Parameter                                       | Type            | Default          | Description                                                                                              |
|-------------------------------------------------|-----------------|------------------|----------------------------------------------------------------------------------------------------------|
| `bootstrap-servers`                             | string          | not set          | broker address: `host:port` or a comma-separated list                                                    |
| `container`                                     | Container       | not set          | broker container settings; started for tests with `@EnableTestKafka` when `bootstrap-servers` is not set |
| `properties`                                    | map             | `{}`             | extra Kafka client properties (`acks`, `security.protocol`, `sasl.*`, etc.)                              |
| `topics`                                        | map             | not set          | topic settings; the key is a regular expression                                                          |
| `expected-groups`                               | list of strings | not set          | SUT consumer groups awaited before a test and during the wait cycle                                      |
| `serializer`, `deserializer`, `excluded-fields` |                 |                  | inherited from the global level                                                                          |
| `ignore`, `ignore-inbound`                      | boolean         | `false` / `true` | not inherited: set the value at the connection or topic level                                            |

A connection without `bootstrap-servers` and without a `container` block starts its own broker
container when the test is annotated with `@EnableTestKafka` (including through a meta-annotation).
The connection settings in `application.yml` alone do not start a container. Set `bootstrap-servers`
to point the connection to an external broker, or set `container.enabled: false` together with an
explicit `bootstrap-servers`. A `container` block takes precedence over `bootstrap-servers`.

### Topic level (`integration.testing.kafka.connections.<NAME>.topics.<REGEX>.*`)

| Parameter         | Type            | Default   | Description                                           |
|-------------------|-----------------|-----------|-------------------------------------------------------|
| `serializer`      | Serde object    | inherited | how to serialize messages from `<inboundMessage>`     |
| `deserializer`    | Serde object    | inherited | how to deserialize captured messages                  |
| `ignore`          | boolean         | `false`   | exclude the topic from sniffer capture; not inherited |
| `ignore-inbound`  | boolean         | `true`    | hide messages sent by the test itself; not inherited  |
| `excluded-fields` | list of strings | inherited | fields excluded from comparison                       |

### Serde object (`serializer` and `deserializer`)

The common fields (`type`, `bean-ref`, `target-class`, `object-mapper-ref`) and the
source selection rules are described in the [Serde overview](../serde/README.md). The
`binary-envelope` field is available only inside `key`/`value`. This section lists
Kafka specifics only:

| Field                       | Description                                                                   |
|-----------------------------|-------------------------------------------------------------------------------|
| `key` / `value` / `headers` | separate Serde settings for key, value and headers                            |
| `properties`                | `configure(Map)` parameters for an FQCN source (`type` with a dot)            |
| `add-type-info-headers`     | `spring-json`/`spring-xml`: add the type to headers during serialization      |
| `use-type-info-headers`     | `spring-json`/`spring-xml`: read the type from headers during deserialization |
| `trusted-packages`          | `spring-json`/`spring-xml`: packages allowed for type resolution (`*` — all)  |

`properties` are inherited and merged by key across global → connection → topic → record → part. They
belong to the serializer/deserializer/`Serde`, not to Kafka clients; use
`connections.<name>.properties` for client properties. With `bean-ref`, `properties` are not applied
(validation error).

The `spring-json` and `spring-xml` providers can be applied to individual parts as well: in
`key`/`value` they work as Spring `JsonSerializer`/`JsonDeserializer` (`__Key_TypeId__` for the key),
and in `headers` as the Spring header mapper (`DefaultKafkaHeaderMapper`).

For `spring-json`/`spring-xml` the `object-mapper-ref` field points to an `ObjectMapper`/`XmlMapper`
bean. When the ref is not set, the single bean of the required type is used; if there is no such
bean, a standard mapper is created, so a separate bean is optional. If several beans of the required
type exist, startup fails with an error — specify `object-mapper-ref`.

### Allowed and forbidden combinations

| Combination                                                                   | Result                                                                                   |
|-------------------------------------------------------------------------------|------------------------------------------------------------------------------------------|
| record-level `type`/`bean-ref`/`target-class`/`object-mapper-ref`             | base for all parts: merged into `key`/`value`/`headers`, a part overrides field by field |
| `type: json` + `key`/`value`/`headers`                                        | allowed: the base is applied to every part, the configured parts override it             |
| `key`/`value`/`headers` without a base                                        | allowed: the record is assembled from the components only                                |
| `type` (provider) + `value`                                                   | allowed: the part gets the base, and its own fields (e.g. `binary-envelope`) are kept    |
| `bean-ref` + `type` at one level                                              | forbidden: mutually exclusive ways to select the source                                  |
| `bean-ref` or fully qualified class name + `target-class`/`object-mapper-ref` | forbidden: these fields are not applied to them                                          |
| `properties` + `bean-ref`                                                     | forbidden: an existing bean is not reconfigured                                          |
| fully qualified class name in `type` + `properties`                           | allowed: `properties` are passed to `configure`                                          |
| `binary-envelope` in the whole-record `serializer`/`deserializer`             | forbidden: the envelope is applied to parts only (`key`/`value`)                         |

An invalid combination fails at context startup, for example:

```text
Invalid serde config at connection[kafka1].topics[order-in].serializer.value: Both 'beanRef' and 'type' are set on the same serde config. ...
```

The message explains what conflicts and how to fix the configuration.

Topic matching by regular expression
------------------------------------

`topics` keys are regular expressions, not exact names. The topic name must fully match the expression.
Rules:

* the first matching expression wins — the order in the file matters;
* the match result is cached on first access to the topic;
* avoid overlapping expressions: otherwise the winner depends on YAML order;
* if nothing matches, the connection settings apply.

```yaml
topics:
  "order-created": # exact name
    serializer:
      type: json
  "order-.*": # anything starting with order-
    deserializer:
      type: json
  ".*-events": # anything ending with -events
    deserializer:
      type: string
```

The `ignore` and `ignore-inbound` flags
---------------------------------------

`ignore: true` — the topic is not captured by the sniffer: application messages from it will not appear
in `<outboundMessage>`. Sending messages to such a topic from the test still works — `<inboundMessage>`
is unaffected.

`ignore-inbound: true` (default) — captured messages that the test itself sent are excluded: they
are recognized by the record identity (topic, partition, offset). Set it to `false` for a "monitor"
connection when you want the full stream, including what the test sent:

```yaml
connections:
  kafka1:
    ignore-inbound: false
    excluded-fields:
      - partition
      - offset
      - timestamp
```

Excluding fields (`excluded-fields`)
------------------------------------

A list of paths that are not compared. Nested paths use dots:

```yaml
excluded-fields:
  - partition
  - offset
  - timestamp
```

Technical fields are excluded most often: `partition`, `offset`, `timestamp` — they always differ and
are not part of the test logic. For headers, use nested paths, for example `headers.source`.

Waiting for SUT readiness (`expected-groups`)
---------------------------------------------

When application containers start asynchronously (for example, after the Spring context is up), the
broker may not have any SUT consumer groups at the moment of the first test. List them in
`expected-groups` so the framework waits for the groups to appear, stabilize and get partitions
assigned:

```yaml
connections:
  kafka1:
    expected-groups:
      - order-processor.input.id
      - order-processor.output.id
```

How it works:

* `start()` only resets the tracking state and never blocks; readiness is awaited when the wait
  completion runs after test initialization, so SUT listeners started by initialization have time to
  come up;
* every stabilization step (`awaitAndCheckActivity()`) first waits up to `startup-stabilization-timeout-seconds`
  for the sniffer assignment and for each expected group to become ready — live members holding
  assigned partitions ("running + assigned") — and, when groups are listed, for all known groups to
  stop rebalancing. On timeout the test fails with a message of the form
  `Kafka wait completion timeout. ...` that names what is not ready:
  `expected consumer groups are not ready: ...` or
  `sniffer is not assigned to all partitions, assigned: ...`;
* only then the lag is awaited, up to `lag-polling-timeout-ms`. Readiness checks run no more often than
  once per `max(readiness-polling-interval-ms, lag-polling-interval-ms)`;
* an empty or missing list does not block: no expected group is required, so group readiness is not
  awaited at all — only the sniffer assignment and the lag are;
* several connections to the same cluster join their lists.

How readiness is determined depends on the mode:

* `inflight = true` (default) — from the application's client state: a group is ready when all of its
  consumers have been assigned partitions; with a manual `assign` it is ready right after the call.
  The broker is not contacted; groups of external processes are not visible — use `inflight = false`
  for them;
* `inflight = false` — through the Admin API: the group must be `STABLE` with live members holding
  assigned partitions.

Limitation of the `inflight = false` mode: groups that assign partitions manually
(`@KafkaListener(topicPartitions = ...)`) appear as `EMPTY` on the broker (they have no group
members), so they must not be listed in `expected-groups` — waiting for them ends with an error. In
`inflight = true` manual `assign` is tracked, and such groups may be listed.

Real broker in tests
--------------------

A Kafka connection starts a broker container by default, but only for tests annotated with
`@EnableTestKafka`. Container settings are read by the pre-Spring probe, so keep
them in `application.yml` or `application-<profile>.yml`:

```yaml
# application-test.yml
integration:
  testing:
    kafka:
      connections:
        kafka1:
```

The bare connection entry is enough: the container is enabled by default, and
`@EnableTestKafka` on the test class activates it. `container.enabled` is a connection setting
(for example, `false` for an external broker), not a container switch.

The container publishes `integration.testing.kafka.connections.kafka1.bootstrap-servers`; the
application and the framework can both use that property. The startup mode is set by
`container.mode`:

* unset — auto-detected from the image: `apache/kafka*` and `confluentinc/cp-kafka` 8.x and above
  start KRaft, `confluentinc/cp-kafka` 7.x and below start ZooKeeper;
* `zookeeper` — embedded ZooKeeper and a ZooKeeper-based broker; the previous embedded Kafka
  behavior;
* `kraft` — KRaft broker; supported by the `apache/kafka` and `confluentinc/cp-kafka` 8.x images;
* `custom` — the image starts itself; `env`, `command` and `wait-log-message` are supplied by the
  user.

When `mode` is not set and the image is not from the `apache/kafka` or `confluentinc/cp-kafka`
families, or a `confluentinc/cp-kafka` tag has no major version (`latest`, a digest), the container
does not start: the error asks to set `mode`. The `custom` mode is
never selected automatically.

Common container settings are inherited: `enabled`, `docker-image`, `command`, `env`,
`wait-timeout-in-seconds`, `reuse-container`, `attach-container-log`, `faketime` and so on. Kafka-specific
overrides are `mode`, `port`, `zookeeper-port`, `cluster-id`, `wait-log-message`, `wait-log-times`
and `start-script`.

An external broker is configured by `container.enabled: false` and an explicit
`bootstrap-servers`.

Complete configuration example
------------------------------

```yaml
# application-test.yml
integration:
  testing:
    kafka:
      connections:
        kafka1:
```

The test class must be annotated with `@EnableTestKafka`; without it the container does not start.

```yaml
# application-test.yml
spring:
  kafka:
    bootstrap-servers: ${integration.testing.kafka.connections.kafka1.bootstrap-servers}

integration:
  testing:
    kafka:
      connections:
        kafka1:
          expected-groups:
            - order-processor
          excluded-fields:
            - partition
            - offset
            - timestamp
          topics:
            "order-in":
              serializer:
                type: json
            "order-out":
              deserializer:
                type: json
                target-class: com.example.kafka.OrderEvent
            "notification-.*":
              serializer:
                type: spring-json
                add-type-info-headers: true
              deserializer:
                type: spring-json
                use-type-info-headers: true
                trusted-packages: "*"
        monitor:
          bootstrap-servers: ${integration.testing.kafka.connections.kafka1.bootstrap-servers}
          ignore-inbound: false
          excluded-fields:
            - partition
            - offset
            - timestamp
```

---
[← Back to Home](../README.md)
