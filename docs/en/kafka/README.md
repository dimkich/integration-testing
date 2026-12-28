Kafka Integration Testing
=========================

[Russian version](../../ru/kafka/README.md)

This module lets you test how your application works with Kafka. Scenarios are described in XML:
the test publishes messages to topics, runs application logic and verifies what the application
sent in response.

How does it work?
-----------------

The framework takes care of the broker side completely:

1. **Sending messages:** before the case, the framework publishes messages from `<inboundMessage>`
   blocks to the specified topics.
2. **Running the test:** your scenario runs — a bean method call (an HTTP request is made through a
   test bean, for example `testRestTemplate`). When the case is triggered by an `<inboundMessage>`,
   this step is just waiting for processing.
3. **Watching topics:** a background consumer (sniffer) reads all user topics and picks up everything
   the application sends.
4. **Checking results:** at the end of the case, the framework compares the captured messages with
   `<outboundMessage>` blocks and shows the difference as a visual Diff.

The framework also waits until the application has actually processed all messages before finishing
the case — see [In-Flight Tracking and Lag Control](In-Flight-and-Lag.md).

Connecting to your project
--------------------------

Kafka is started automatically via Testcontainers, so Docker is required to run the tests. All your
test class needs is:

```java
package com.example.kafka;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.kafka.EnableTestKafka;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.stream.Stream;

@EnableTestKafka // <-- This annotation enables Kafka test support
@SpringBootTest
public class OrderKafkaIntegrationTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> kafkaTests() throws Exception {
        // Point the builder to your XML test file
        return dynamicTestBuilder.build("tests/kafka-order.xml");
    }
}
```

`@EnableTestKafka` enables Kafka test support: the framework waits for messages sent via
`KafkaProducer.send(...)` to finish before assertions and turns on in-flight tracking (see below).
The same annotation starts the broker containers declared in the local configuration.

A connection starts its own broker container by default. Put the container settings in the local
configuration (`application*.yml`), because they are read by the pre-Spring probe:

```yaml
# application-test.yml
integration:
  testing:
    kafka:
      connections:
        kafka1:
```

The bare connection entry is enough: the container is enabled by default and starts only for a
test annotated with `@EnableTestKafka` (including via a meta-annotation). Without the annotation,
declaring the connection in `application.yml` does not start a container. A profile file
(`application-test.yml`) is read only when the profile is active.

The container publishes `${integration.testing.kafka.connections.kafka1.bootstrap-servers}`; both
the application and the framework can use it:

```yaml
# application-test.yml
spring:
  kafka:
    bootstrap-servers: ${integration.testing.kafka.connections.kafka1.bootstrap-servers}   # application clients

integration:
  testing:
    kafka:
      connections:
        kafka1:
          # serde and topic settings; bootstrap-servers comes from the container
```

The default image keeps the previous embedded Kafka behavior: Confluent 7.x with an embedded
ZooKeeper. The startup mode is set by `container.mode` (`zookeeper`, `kraft`, `custom`); when it is
not set, the mode is detected from the image: `apache/kafka*` and `confluentinc/cp-kafka` 8.x and
above are KRaft, `confluentinc/cp-kafka` 7.x and below are ZooKeeper. For images from other
families, `latest`, digests and mirrored images set `mode` explicitly: without a mode such a
container does not start. `custom` means the image starts as is, and the user supplies `env`,
`command` and `wait-log-message`; this mode is never selected automatically. An external broker is
configured by `container.enabled: false` and an explicit `bootstrap-servers` without the
`container` block.

> **Tip:** the default `inflight = true` mode is the main and fastest one: lag is computed from the
> application's clients without contacting the broker. Use
> `@EnableTestKafka(inflight = false)` (Admin API) only when the application's clients are not
> available (for example, the SUT runs in another process) — it queries the broker on every lag check
> and is therefore slower. See [In-Flight Tracking and Lag Control](In-Flight-and-Lag.md) for details.

Quick start: your first test
----------------------------

Create the file `src/test/resources/tests/kafka-order.xml`. The example uses the default serde
settings (string key/value), so no extra topic configuration is needed:

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- @formatter:off -->
<test type="Container">
    <!-- Case 1: the application is triggered by a Kafka message -->
    <test type="Case" name="Order processed">
        <inboundMessage type="KafkaRecord" connection="kafka1" topic="order-in">
            <key>order-1</key>
            <value>{"orderId": 1}</value>
        </inboundMessage>

        <!-- Verify that the application sent the result -->
        <outboundMessage type="KafkaRecord" connection="kafka1" topic="order-out">
            <key>order-1</key>
            <value>{"orderId": 1, "status": "PROCESSED"}</value>
        </outboundMessage>
    </test>

    <!-- Case 2: the application is triggered by a method call -->
    <test type="Case" name="Order processed via service call">
        <bean>orderService</bean>
        <method>processOrder</method>
        <arg>order-2</arg>

        <outboundMessage type="KafkaRecord" connection="kafka1" topic="order-out">
            <key>order-2</key>
            <value>{"orderId": 2, "status": "PROCESSED"}</value>
        </outboundMessage>
    </test>
</test>
```

How to read this test:

* a case is triggered **either** by a message **or** by a method call — these are two mutually exclusive
  ways to start it:
  * `<inboundMessage>` — a message the framework publishes to Kafka, which the application listener
    processes;
  * `<bean>`/`<method>`/`<arg>` — a regular call to an application bean method;
* if a single case has both `<inboundMessage>` and `<bean>`/`<method>`, the method call is ignored — the
  framework only sends the message;
* `<outboundMessage>` — a message the application must send to the `order-out` topic.

The `<outboundMessage>` comparison runs after the framework makes sure processing has finished, so no
`Thread.sleep` is needed in tests.

What the module can do
----------------------

| Capability                                                           | Where to read                                                |
|----------------------------------------------------------------------|--------------------------------------------------------------|
| Sending messages from the test and asserting application responses   | [Kafka Records](Records-and-Headers.md)                      |
| Headers, including repeated ones; partitions and time                | [Kafka Records](Records-and-Headers.md)                      |
| Tombstone records (key without value)                                | [Kafka Records](Records-and-Headers.md)                      |
| Serde setup: String, JSON, XML, YAML, bytes, Spring JSON/XML         | [Serde](Serde.md)                                            |
| Multiple broker connections, topic regex patterns                    | [Configuration](Configuration.md)                            |
| Waiting until the application processes all messages                 | [In-Flight Tracking and Lag Control](In-Flight-and-Lag.md)   |
| Topics created during the test, pattern subscriptions, manual assign | [In-Flight Tracking and Lag Control](In-Flight-and-Lag.md)   |
| Transactions: commit, abort, offset commit                           | [In-Flight Tracking and Lag Control](In-Flight-and-Lag.md)   |
| Failed messages and uncommitted offsets                              | [Error Scenarios and Uncommitted Offsets](Error-Handling.md) |
| Custom formats and serializers                                       | [Extensibility](Extensibility.md)                            |
| Diagnosing typical errors                                            | [Troubleshooting](Troubleshooting.md)                        |

---
[← Back to Home](../README.md)
