Test Hierarchy
==============

[Russian version](../ru/Test-Hierarchy.md)

Test Structure
--------------

Tests form a tree of containers, cases and parts:

```text
<test type="Container">                  file root, name may be omitted
├── <test type="Container" name="...">   nested container
│   └── <test type="Case" name="...">    test case
│       └── <test type="Part" name="..."> part of the case
└── <test type="Case" name="...">
    └── <test type="Part" name="...">
```

Containers can be nested to any depth. An executable leaf is either a `Case` without `Part`
or any `Part`.

Test Types
----------

| Type        | Where It Lives               | What It Contains                    | What It Runs                                                                                         |
|-------------|------------------------------|-------------------------------------|------------------------------------------------------------------------------------------------------|
| `Container` | root or inside a `Container` | nested `Container` and `Case`       | nothing: groups tests and declares shared settings                                                   |
| `Case`      | only inside a `Container`    | an action or `Part`                 | an action; when it holds `Part`, it only groups steps and its own action is ignored                  |
| `Part`      | only inside a `Case`         | an action, no child tests           | always runs an action                                                                                |

Hierarchy Rules
---------------

1. **The file root is a `Container`.**

   ```xml
   <!-- ✅ Root is Container -->
   <test type="Container">
       <test type="Case" name="create order">
           <bean>orderService</bean>
           <method>create</method>
       </test>
   </test>

   <!-- ❌ Root must be Container -->
   <test type="Case" name="create order">
       <bean>orderService</bean>
       <method>create</method>
   </test>
   ```

2. **`name` is set on every test except the root.** The name is shown in the JUnit report,
   used for filtering and included in the full test name.

   ```xml
   <!-- ✅ name on the container and the case -->
   <test type="Container">
       <test type="Container" name="orders">
           <test type="Case" name="create order">
               <bean>orderService</bean>
               <method>create</method>
           </test>
       </test>
   </test>

   <!-- ❌ The case has no name -->
   <test type="Container">
       <test type="Case">
           <bean>orderService</bean>
           <method>create</method>
       </test>
   </test>
   ```

3. **A `Case` can only be inside a `Container`.**

   ```xml
   <!-- ✅ Case inside Container -->
   <test type="Container">
       <test type="Case" name="create order">
           <bean>orderService</bean>
           <method>create</method>
       </test>
   </test>

   <!-- ❌ Case inside Case -->
   <test type="Container">
       <test type="Case" name="place order">
           <test type="Case" name="create order">
               <bean>orderService</bean>
               <method>create</method>
           </test>
       </test>
   </test>
   ```

4. **A `Part` can only be inside a `Case`.**

   ```xml
   <!-- ✅ Part inside Case -->
   <test type="Container">
       <test type="Case" name="place order">
           <test type="Part" name="create">
               <bean>orderService</bean>
               <method>create</method>
           </test>
           <test type="Part" name="pay">
               <bean>paymentService</bean>
               <method>pay</method>
           </test>
       </test>
   </test>

   <!-- ❌ Part inside Container -->
   <test type="Container">
       <test type="Part" name="create">
           <bean>orderService</bean>
           <method>create</method>
       </test>
   </test>
   ```

5. **An executable leaf must have an action.** A `Case` without `Part` and any `Part` must call
   a bean method or send an inbound message.

   ```xml
   <!-- ❌ The case without Part has no action -->
   <test type="Container">
       <test type="Case" name="empty case"/>
   </test>
   ```

### Structure Validation

During execution the framework validates the hierarchy and reports a violation with a clear
error:

| Violation                  | Error text                                                          |
|----------------------------|---------------------------------------------------------------------|
| Root is not `Container`    | `Root <test> must be of type="Container"`                           |
| `Case` outside `Container` | `<test type="Case"> can only be a child of <test type="Container">` |
| `Part` outside `Case`      | `<test type="Part"> can only be a child of <test type="Case">`      |
| Leaf without an action     | `Test "<full name>" has no bean method call`                        |

Test Start Modes
----------------

A test starts an action in one of two ways:

1. **Spring bean method call** --- `<bean>` and `<method>` with `<arg>` arguments and the expected
   `<result>`.
2. **Inbound message** --- `<inboundMessage type="...">`.

```xml
<!-- 1. Bean method call -->
<test type="Container">
    <test type="Case" name="greeting">
        <bean>greetingService</bean>
        <method>greet</method>
        <arg>World</arg>
        <result>Hello, World!</result>
    </test>
</test>

<!-- 2. Inbound message -->
<test type="Container">
    <test type="Case" name="process order">
        <inboundMessage type="KafkaRecord" connection="kafka1" topic="order-in">
            <key>order-1</key>
            <value>{"orderId": 1}</value>
        </inboundMessage>
        <outboundMessage type="KafkaRecord" connection="kafka1" topic="order-out">
            <key>order-1</key>
            <value>{"orderId": 1, "status": "PROCESSED"}</value>
        </outboundMessage>
    </test>
</test>
```

⚠️ **Important:** `bean`/`method` and `inboundMessage` are mutually exclusive start modes. When
`inboundMessage` is set, the framework only sends the message and does not call `bean`/`method`.
The outcome is verified via `<outboundMessage>` and `<diff>`; message types and attributes are
described in the documentation of the corresponding module (Kafka, Redis, Web).

State and Inheritance
---------------------

`init` declares the **target state** of the environment: data in the database, cache keys, time,
bean properties and so on. It is not a one-off action before a single test: the framework brings
the environment to the declared state and restores it even if a test has changed it. By default,
the state is restored before every `Case` in the declaring test's subtree; the `applyTo` attribute
selects another level.

### How `init` Is Inherited

* In a `Container` the declaration applies to the whole subtree: the state is restored before
  every `Case` in that subtree, including nested containers.
* In a `Case` the declaration supplements the inherited one and applies to the case itself and all
  its `Part`.
* In a `Part` the declaration supplements the state from this part until the end of the case and
  does not leak into the next `Case`.
* A nested declaration supplements or overrides the inherited one for the same settings.
* `applyTo` selects the level explicitly: `TestCase` --- before every case, `TestPart` --- before
  every part, `TestLeaf` --- before every executable leaf (a standalone `Case` and every `Part`).
  See [Initialization](Initialization.md) for the full list and merge rules.

At the start of every `Case`, `stubCall` and `webStubCall` counters are also reset: the case
starts again from the first result, while `Part` nodes of one case continue the shared sequence.

### Storages and `diff`

* `SqlStorageInit` manages only the listed tables.
* `KeyValueStorageInit` and `S3StorageInit` at the container or case level declare the complete
  storage content (extra keys and objects are removed), while inside a `Part` they only add or
  update the declared entries.
* If a file has no `init` of a storage kind at all, the framework leaves that storage untouched.
* A leaf's `diff` is calculated from the state after its `init` is applied and before the action.
  Within a case, each part is compared against the state after the previous part.

### Example: State Is Restored Between Cases

```xml
<test type="Container">
    <!-- Applies to all nested cases and is restored before each of them -->
    <init type="SqlStorageInit" name="dataSource">
        <tablesToClear>orders</tablesToClear>
    </init>

    <test type="Case" name="create order">
        <bean>orderService</bean>
        <method>create</method>
        <arg>ORDER-1</arg>
        <diff storage="dataSource">
            <insert key="orders/ORDER-1">
                <id>ORDER-1</id>
                <status>NEW</status>
            </insert>
        </diff>
    </test>

    <test type="Case" name="create the same order again">
        <!-- The table is cleared again even though the previous case inserted an order -->
        <bean>orderService</bean>
        <method>create</method>
        <arg>ORDER-1</arg>
        <diff storage="dataSource">
            <insert key="orders/ORDER-1">
                <id>ORDER-1</id>
                <status>NEW</status>
            </insert>
        </diff>
    </test>
</test>
```

Both cases start with an empty `orders` table and therefore see the same `diff`: the order
created in the first case does not remain in the second one. Without `SqlStorageInit`, the table
would not be cleared and creating `ORDER-1` again would conflict with the existing row.

### Example: Steps Within a Case

```xml
<test type="Container">
    <test type="Case" name="full order cycle">
        <!-- Cleared once before the first part of the case -->
        <init type="SqlStorageInit" name="dataSource">
            <tablesToClear>orders</tablesToClear>
        </init>

        <test type="Part" name="create">
            <bean>orderService</bean>
            <method>create</method>
            <arg>ORDER-1</arg>
            <diff storage="dataSource">
                <insert key="orders/ORDER-1">
                    <id>ORDER-1</id>
                    <status>NEW</status>
                </insert>
            </diff>
        </test>

        <test type="Part" name="pay">
            <!-- The order from the previous part is still there: no reset between parts -->
            <bean>paymentService</bean>
            <method>pay</method>
            <arg>ORDER-1</arg>
            <diff storage="dataSource">
                <update key="orders/ORDER-1">
                    <status>PAID</status>
                </update>
            </diff>
        </test>
    </test>
</test>
```

Here the case's `init` is applied before the first part, and the storage state passes from
`create` to `pay` without a reset. The `diff` of the second part is calculated from the state
after the first part, so it contains only the status change. This `init` is declared in the case
itself, so it does not pass to the next `Case`: if the next case needs the same clearing, declare
it in a container.

### `Case` vs `Part` Comparison

| Characteristic             | `Case`                                                         | `Part`                                                              |
|----------------------------|----------------------------------------------------------------|---------------------------------------------------------------------|
| Role                       | standalone test or group of steps                              | one step of a multistep scenario                                    |
| Where it lives             | only in a `Container`                                          | only in a `Case`                                                    |
| `init`                     | declares the case state and supplements the inherited one      | supplements the case state from this part until the end of the case |
| State from other tests     | restored before every case according to `init`                 | kept from the previous parts of the same case                       |
| Stub counters              | reset at the start of the case                                 | continue the case sequence                                          |
| When to use                | independent scenarios                                          | dependent steps of one scenario                                     |

Use separate `Case` nodes when scenarios are independent and each declares its required state.
Use `Part` when steps of one scenario must see each other's changes.

Test Attributes
---------------

| Attribute  | Type    | Required              | Description                                                          |
|------------|---------|-----------------------|----------------------------------------------------------------------|
| `type`     | String  | Yes                   | Test type: `Container`, `Case`, `Part`                               |
| `name`     | String  | Yes (except root)     | Test name: shown in the JUnit report, used for filtering             |
| `disabled` | Boolean | No                    | Disables the test (`true`/`false`, default `false`)                  |

### `disabled` Inheritance

If a parent is disabled, all child tests are skipped as well:

```xml
<test type="Container" name="orders" disabled="true">
    <!-- Both cases are skipped -->
    <test type="Case" name="create order">
        <bean>orderService</bean>
        <method>create</method>
    </test>
    <test type="Case" name="pay order">
        <bean>paymentService</bean>
        <method>pay</method>
    </test>
</test>
```

Test Fields
-----------

| Field             | Type                  | Description                                                       |
|-------------------|-----------------------|-------------------------------------------------------------------|
| `bean`            | String                | Spring bean name for method call                                  |
| `method`          | String                | Method name to call                                               |
| `args`            | List<Object>          | Method arguments (repeated `<arg>`)                               |
| `result`          | Object                | Expected execution result                                         |
| `stubCall`        | List                  | Expected stub calls (`<stubCall>`)                                |
| `webStubCall`     | List                  | Expected HTTP calls of web stubs (`<webStubCall>`)                |
| `inboundMessage`  | AbstractMessage       | Inbound message that starts the test (`<inboundMessage>`)         |
| `outboundMessage` | List<AbstractMessage> | Expected outbound messages (`<outboundMessage>`)                  |
| `diff`            | List<StorageDiff>     | Expected storage changes (`<diff>`)                               |
| `custom`          | Map                   | Custom test data                                                  |
| `init`            | List<TestInit>        | Initialization before the test (`<init>`)                         |
| `before`/`after`  | List<TestHook>        | Hooks before/after the test (`<before>`/`<after>`)                |

💡 **Note:** `init`, `before`/`after`, `stubCall` and `diff` are described in
[Initialization](Initialization.md), [Stubs](Stubs.md) and [Storage Changes](Storage-Diff.md).

Examples
--------

### Minimal File

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <test type="Case" name="create order">
        <bean>orderService</bean>
        <method>create</method>
        <arg>ORDER-1</arg>
        <result>CR-42</result>
    </test>
</test>
```

### Nested Containers and a Multistep Case

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <test type="Container" name="orders">
        <test type="Case" name="create order">
            <bean>orderService</bean>
            <method>create</method>
            <arg>ORDER-1</arg>
        </test>
        <test type="Case" name="pay order">
            <test type="Part" name="charge">
                <bean>paymentService</bean>
                <method>pay</method>
                <arg>ORDER-1</arg>
            </test>
            <test type="Part" name="check status">
                <bean>orderService</bean>
                <method>getStatus</method>
                <arg>ORDER-1</arg>
                <result>PAID</result>
            </test>
        </test>
    </test>
    <test type="Container" name="delivery">
        <test type="Case" name="ship order">
            <bean>deliveryService</bean>
            <method>ship</method>
            <arg>ORDER-1</arg>
        </test>
    </test>
</test>
```

Test Filtering
--------------

You can run only specific branches of the tree by a name path from the root:

```java
@TestFactory
Stream<DynamicNode> tests() throws Exception {
    // Run only "orders" → "create order"
    return dynamicTestBuilder.build("tests/all.xml", List.of("orders", "create order"));
}
```

### How the Filter Works

The filter selects a **path from the root** by test names. The root is not part of the path;
a nested container and a case are listed in nesting order. If the list ends before a leaf, the
whole subtree of the selected test is run.

For the file from the example "Nested Containers and a Multistep Case":

```java
// Only "orders" → "create order"
dynamicTestBuilder.build("tests/all.xml", List.of("orders", "create order"));

// The whole "orders" subtree
dynamicTestBuilder.build("tests/all.xml", List.of("orders"));

// Only "delivery" → "ship order"
dynamicTestBuilder.build("tests/all.xml", List.of("delivery", "ship order"));

// All tests in the file
dynamicTestBuilder.build("tests/all.xml");
```

### Full Test Name

The framework builds the full name from the names of all parents and the test itself:

```xml
<test type="Container">
    <test type="Container" name="orders">
        <test type="Case" name="pay order">
            <test type="Part" name="charge">
                <bean>paymentService</bean>
                <method>pay</method>
            </test>
        </test>
    </test>
</test>
```

Full name: `"orders", "pay order", "charge"`. It is shown in JUnit reports and used for filtering.

Why This Hierarchy?
-------------------

| Reason                       | Explanation                                                                                                                               |
|------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------|
| **Logical grouping**         | `Container` combines related scenarios by module, feature or API                                                                          |
| **Partial execution**        | You can run individual branches via the name filter in `DynamicTestBuilder.build(path, allowedNames)`                                     |
| **Shared settings**          | `init` in a container is declared once and applies to the whole subtree without copying                                                   |
| **State restoration**        | `init` declares a state that is restored before every case or at the `applyTo` level, even if a test changed it                           |
| **Dependent steps**          | `Part` nodes inside a `Case` share state --- convenient for multistep scenarios                                                           |
| **Stub reset**               | Each `Case` starts from the first `stubCall` result; `Part` nodes of one case share the sequence                                          |
| **Readability**              | The hierarchy reflects the business scenario structure (group → scenario → step)                                                          |
| **Reporting**                | JUnit displays the hierarchy in reports, simplifying navigation through results                                                           |
