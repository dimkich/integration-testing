ZooKeeper Integration Testing
=============================

[Russian version](../../ru/zookeeper/README.md)

This module tests an application that works with ZooKeeper. Test data is declared in XML:
the framework prepares znodes, runs the scenario and compares the managed tree before and
after the test.

The framework opens its **own ZooKeeper session** and does not use the application's client
(Curator, ZooKeeper, Spring Cloud Zookeeper), so the library used by the system under test
does not matter.

How It Works
------------

1. **Data preparation.** Before a test, `<init type="KeyValueStorageInit" name="...">` is
   applied: declared nodes are created and nodes absent from the declaration are deleted.
   After a full apply the baseline for the verification is known without another read.
2. **Test execution.** The application creates, updates or deletes znodes and sets watches.
3. **State reading.** After the test, the framework checks the changes through the watch and the
   barrier write and reads only the changed paths as a batch, without another `sync`. Without the
   watch it syncs with the server and reads the managed subtree level by level: one batched
   request per level instead of one request per node. An additive declaration inside a `Part`
   applies only its own nodes and overlays them on the known tree. An unchanged subtree is not
   read, and the events of the init/`clearAll` writes that established the baseline do not cause
   another read.
4. **Verification.** The difference between the snapshots is compared with `<diff>`:
   `insert`, `update` and `delete` by path.

ZooKeeper does not expose watch events to a third-party observer: the framework sees only
the final state. A reaction to a watch is awaited with the regular wait-completion
(`@MethodCountingAwait`, `@MethodPairAwait`, etc.).

Setup
-----

```java
@EnableTestZookeeper
@SpringBootTest
@ActiveProfiles("test")
public class ZookeeperIntegrationTest {

    private final DynamicTestBuilder dynamicTestBuilder;

    @Autowired
    public ZookeeperIntegrationTest(DynamicTestBuilder dynamicTestBuilder) {
        this.dynamicTestBuilder = dynamicTestBuilder;
    }

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("tests/zookeeper.xml");
    }
}
```

`@EnableTestZookeeper` activates the container declared in the configuration:

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          root-path: /test
          default-schema:
            type: string
```

The default image is `zookeeper:3.9.7` and the default port is `2181`. The container
publishes `host`, `port` and `connect-string`; the application may reference them:

```yaml
spring:
  cloud:
    zookeeper:
      connect-string: ${integration.testing.zookeeper.connections.zk.connect-string}
```

For an external ZooKeeper, set `connect-string` or `host`. If the connection has a `container`
block, disable the container with `container.enabled: false`: with `enabled: true` (the default) the
container starts even when `connect-string` or `host` is set. Without a `container` block, a
configured `connect-string` or `host` already makes the connection external.

Shutdown
--------

When a Spring context closes, the module closes the change tracker and the ZooKeeper clients while
the container is still available, and the container is released after the ordinary beans; raw
`ZooKeeper` beans of the application that already exist are closed in background threads so the
context does not wait for the session timeout.

When the JUnit session ends, the probe stops only containers not held by any application context;
containers of cached Spring contexts are stopped when those contexts close. No separate JUnit
extension is required: the same order applies to application tests that use the module.

Quick Start
-----------

```xml
<test type="Container" name="ZooKeeper">
    <init type="KeyValueStorageInit" name="zk"/>

    <test type="Case" name="Service writes a configuration">
        <bean>configService</bean>
        <method>activate</method>

        <diff storage="zk">
            <insert key="/test/config">ACTIVE</insert>
        </diff>
    </test>
</test>
```

Initialization
--------------

A declaration is the complete content of the managed subtree. At a container or case
boundary undeclared nodes are removed and declared nodes are created or updated. Inside a
`Part` the declaration is additive: it only creates or updates its own nodes.

```xml
<init type="KeyValueStorageInit" name="zk">
    <map type="LinkedHashMapStringObject">
        <entry key="/test/config" type="ZookeeperNode">
            <data type="LinkedHashMap">
                <mode>ACTIVE</mode>
            </data>
        </entry>
        <entry key="/test/leader" type="ZookeeperNode">
            <data>node-1</data>
            <ephemeral>true</ephemeral>
        </entry>
        <entry key="/test/lock" type="ZookeeperNode"/>
    </map>
</init>
```

An empty `<init type="KeyValueStorageInit" name="zk"/>` declares the managed subtree empty.
The `root-path` itself is kept.

Diff Format
-----------

| Entry                                                         | Meaning                         |
|---------------------------------------------------------------|---------------------------------|
| `<insert key="/test/config">ACTIVE</insert>`                  | the node was created            |
| `<update key="/test/config">DONE</update>`                    | the data changed                |
| `<delete key="/test/config"/>`                                | the node was removed            |
| `<insert key="/test/leader" ephemeral="true">node-1</insert>` | an ephemeral node was created   |
| `<insert key="/test/lock" noData="true"/>`                    | a node without data was created |

`noData="true"` distinguishes a node without data from a node with empty data.
A deleted subtree is collapsed into one `delete` of its topmost node by default
(`collapse-deleted-subtrees: false` disables this).

Isolation
---------

* `root-path` is the management boundary; the default is `/`. On a shared ZooKeeper always
  configure a dedicated subtree.
* The `/zookeeper` and `/.integration-testing-zookeeper` subtrees are always protected.
* `ignore: true` on a path schema takes the whole subtree out of management: it is invisible
  to the diff, is not cleaned, and declarations below it are rejected.
* Data outside `root-path` is neither read nor changed.

Serde
-----

Node data may be a string, JSON, XML, YAML or raw bytes. A schema is selected by the longest
path prefix:

```yaml
integration:
  testing:
    zookeeper:
      connections:
        zk:
          root-path: /test
          default-schema:
            type: string
          schemas:
            "[/test/config]":
              type: json
              target-class: com.example.AppConfig
            "[/test/locks]":
              ignore: true
```

In YAML, keys containing `/` use bracket notation: `"[/test/config]"`.
Supported settings: `type`, `bean-ref`, `target-class`, `object-mapper-ref`,
`binary-envelope` and `excluded-fields`.

Watches and Asynchrony
----------------------

Watches are served on the SUT side. If a handler writes to ZooKeeper, await it with the
regular wait-completion:

```java
@MethodCountingAwait(
        pointcut = "t.name('com.example.ConfigWatcher') && m.name('onEvent')")
```

After the action the framework waits for the watch events through the barrier write and reads
the changed paths; without the watch it sends `sync` and reads the tree. Writes that already
happened are therefore visible in the diff.

Limitations
-----------

* The container is a single server; an ensemble is not emulated.
* `sequential` node names are generated by the server and depend on the parent's counter.
  Use `ignore` for technical subtrees and assert the SUT behavior.
* Batched reads use a read-only `multi` and require ZooKeeper 3.6+; the module image is 3.9.7.
  The compatibility matrix covers clients 3.6.4–3.9.7.
* ACL, TTL/container nodes and SASL have no declarative syntax yet. The container starts
  with `zookeeper.extendedTypesEnabled=true`, so the SUT may use extended types.
* TLS is configured by ZooKeeper JVM properties, not per connection.

Next Steps
----------

* **[Configuration](Configuration.md)** — connections, containers, `root-path` and path
  schemas.
* **[Data and Diff](Data-and-Diff.md)** — `ZookeeperNode`, ephemeral nodes, serde and
  common scenarios.

---
[← Back to Home](../README.md)
