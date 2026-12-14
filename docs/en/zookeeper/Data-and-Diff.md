Data and Diff
=============

[Russian version](../../ru/zookeeper/Data-and-Diff.md)

Initialization
--------------

ZooKeeper uses the standard `KeyValueStorageInit`. A map key is an absolute znode path, a
value is either the node data or a full `ZookeeperNode`.

### Shorthand

```xml
<init type="KeyValueStorageInit" name="zk">
    <map type="LinkedHashMapStringObject">
        <entry key="/test/status">ACTIVE</entry>
        <entry key="/test/part">ONE</entry>
    </map>
</init>
```

The value is passed to the serde configured for the path. With the default string schema it
is a plain string; with a JSON schema it is a structure serialized to JSON.

### Full Form

```xml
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
```

* `<data>` is the node data; a missing or empty `<data>` means a node without data;
* `<ephemeral>true</ephemeral>` creates an ephemeral node;
* a node without `<data>` is a znode without data.

An ephemeral node declared in an init belongs to the **framework session**. It lives as long
as the test context and disappears when the session is closed. This is useful for simulating
another live participant (lease, discovery, lock), but a node created by the framework cannot
be used to test "the node disappeared after the SUT session closed".

Full and Additive Apply
-----------------------

* At a container or case boundary the declaration is **complete**: nodes absent from it are
  removed, declared nodes are created or updated.
* Inside a `Part` the declaration is **additive**: only its own nodes are created or
  updated; nothing is removed.
* An empty `name="zk"` declaration clears the managed subtree, but not the `root-path`
  itself.
* Implicit parents are created as persistent parent nodes; their data is not managed unless
  the parent is declared explicitly.
* A repeated full declaration is compared with the current tree, so unchanged nodes are not
  rewritten.
* A full comparison reads the tree level by level: one `multi` per 256 paths of a level (data
  and children), so the request count depends on the depth and width, not on the node count.
  An additive declaration reads only the declared paths and their parents, without walking the
  whole subtree.
* Changes are applied in batches: `create`, `update` and `delete` go in one `multi` (up to 512
  operations or 512 KB) instead of one request per node. A mode switch is a deletion followed by
  a creation of the same path, so it is batched as well.
* After a successful apply the next baseline is taken from the applied state without another
  read. An additive apply overlays its changed nodes on the known tree, so its result becomes the
  baseline without a read too.
* With `watch-changes: true` (the default) the framework keeps a persistent recursive watch on
  `/` and a technical `/.integration-testing-zookeeper/...` barrier znode. When nothing changed,
  the baseline and the diff are taken from the last snapshot without reading the tree: a no-op
  test costs two barrier requests. A change is read as batches of 512 paths reported by the
  watch, without another `sync`, because the successful barrier has already synchronized the
  connected server. Events of the writes that `init` or `clearAll` used to establish the baseline
  are treated as own writes: a path is not read only when the number of events matches the number
  of writes. An extra or a missing event, as well as a mixed change, falls back to a regular read.
  A delete-only change updates the tree by removing the paths without reading their data. A full
  read remains for the initial snapshot, a session replacement or reconnect, a failed
  watch/barrier and an inconsistent partial result; a partial read is never more expensive than
  a full walk, however many paths changed. A repeated init or `clearAll` reuses the known tree.
  `watch-changes: false` removes the technical node and restores the read-only behaviour.
* Request budget per leaf (watch enabled): no-op — 2 barrier requests; init with `W` write
  batches — 2 barriers + `W`; a change of `K` paths — 2 barriers + `ceil((K+1)/512)` reads; a
  delete-only change — 2 barriers without a read; the first snapshot, a lost watch or an error —
  a full read (with `sync` when the barrier did not drain, batches of 256 paths per level).

Diff
----

```xml
<diff storage="zk">
    <insert key="/test/config">ACTIVE</insert>
    <update key="/test/status">DONE</update>
    <delete key="/test/old"/>
    <insert key="/test/leader" ephemeral="true">node-1</insert>
    <insert key="/test/lock" noData="true"/>
</diff>
```

| Entry              | Meaning                                          |
|--------------------|--------------------------------------------------|
| `insert`           | the node appeared                                |
| `update`           | the node data changed                            |
| `delete`           | the node disappeared                             |
| `ephemeral="true"` | the node is ephemeral                            |
| `noData="true"`    | the node has no data; it differs from empty data |

Empty data (`""`) is written as `<insert key="/test/empty"></insert>`, a node without data
as `<insert key="/test/lock" noData="true"/>`.

### Subtree Deletion

A deleted subtree is collapsed into one `delete` of its topmost node by default:

```xml
<delete key="/test/subtree"/>
```

All descendants are implied. Set `collapse-deleted-subtrees: false` to assert every removed
znode separately.

### Isolation and Ignoring

* Everything outside `root-path` is neither read nor changed.
* The `/zookeeper` and `/.integration-testing-zookeeper` subtrees are always protected.
* `ignore: true` on a path schema takes the whole subtree out of management: it is absent
  from the diff, is not cleaned, and declarations below it are rejected.

Serde
-----

Node data may be a string, JSON, XML, YAML or raw bytes. JSON example:

```yaml
schemas:
  "[/test/config]":
    type: json
    target-class: com.example.AppConfig
```

```xml
<init type="KeyValueStorageInit" name="zk">
    <map type="LinkedHashMapStringObject">
        <entry key="/test/config" type="ZookeeperNode">
            <data type="AppConfig">
                <mode>ACTIVE</mode>
            </data>
        </entry>
    </map>
</init>
```

The diff of a changed JSON node writes only changed fields:

```xml
<update key="/test/config" type="AppConfig">
    <mode>DRAIN</mode>
</update>
```

For raw bytes use `type: bytes` and Base64 in XML (`type="byte[]"`).
`excluded-fields` removes technical fields from the comparison.

Watches and Asynchronous Processing
-----------------------------------

ZooKeeper keeps watch events only for the client that set them: the framework sees only the
final tree. If the SUT reacts to a watch and writes the result to ZooKeeper, await the
handler with the regular wait-completion:

```java
@MethodCountingAwait(
        pointcut = "t.name('com.example.ConfigWatcher') && m.name('onEvent')")
```

After the action the framework waits for the watch events through the barrier write and reads
the changed paths; without the watch it sends `sync` and reads the tree. Writes that already
happened are therefore included in the diff.

Common Scenarios
----------------

### Configuration

1. Declare the configuration node in `<init>`.
2. Call a service method.
3. Assert `<diff>` and the updated bean with wait-completion.

### Another Live Participant

Declare an ephemeral node in `<init>`; a generator or registry sees an occupied id or a
registered instance. For scenarios where the participant must react to events (leader
election, lock contention), use a real second client in a test bean: a static node does not
participate in the protocol.

### Lease (for example, Snowflake)

* Keep the lease tree under a dedicated `root-path`.
* Close the SUT client/singleton after the case; resetting ZooKeeper alone is not enough,
  because the generator may keep a local lease.
* An ephemeral lease disappears with the session, so fixed-name node ids are reused.
* Do not assert a concrete id for sequential nodes: the suffix depends on the parent's
  counter. Assert invariants (uniqueness, lease existence, no collisions) or use `ignore`.

### Service Discovery

Ephemeral registration nodes appear in the diff with `ephemeral="true"`. For deregistration,
close the participant session and await the discovery reaction with wait-completion.

---
[← Back to Home](../README.md)
