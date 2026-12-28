Test Hierarchy
==============

Test Structure
--------------

The framework uses a three-level test hierarchy to organize test scenarios:

```
test type="Container" (root, required, name not required)  
├── test type="Container" (nested container, name required)  
│   ├── test type="Container" (can nest deeper, name required)  
│   └── test type="Case" (test case, name required)  
│       └── test type="Part" (test part, name required)  
└── test type="Case" (test case, name required)  
    └── test type="Part" (test part, name required)  

```

Test Types
----------

| Type        | Description                     | Can Be Parent       | Can Be Child             | Runs a Test                               | `name`                                     |
|-------------|---------------------------------|---------------------|--------------------------|-------------------------------------------|--------------------------------------------|
| `Container` | Logically groups tests          | `Container`, `Case` | Root or `Container` only | **No** (only groups)                      | Not required for root, required for nested |
| `Case`      | Standalone test or `Part` steps | `Part`              | `Container` only         | **Yes**, or holds `Part` instead          | **Required**                               |
| `Part`      | Step of multistep test          | No                  | `Case` only              | **Yes** (required)                        | **Required**                               |

Hierarchy Rules
---------------

### Mandatory Rules

1. **Root is always `Container`**

   ```
   xml  
   <!-- ✅ Correct: root without name -->  
   <test type="Container">  
       <test type="Case" name="test1">...</test>  
   </test>  

   <!-- ❌ Error: root must be Container -->  
   <test type="Case" name="root">  
       <bean>service</bean>  
   </test>  

   ```

2. **`name` is required for all except root**

   ```
   xml  
   <!-- ✅ Correct -->  
   <test type="Container">  
       <test type="Case" name="scenario1">...</test>  
       <test type="Container" name="group">  
           <test type="Case" name="scenario2">...</test>  
       </test>  
   </test>  

   <!-- ❌ Error: Case without name -->  
   <test type="Container">  
       <test type="Case">...</test>  
   </test>  

   ```

3. **`Case` only inside `Container`**

   ```
   xml  
   <!-- ✅ Correct -->  
   <test type="Container">  
       <test type="Case" name="test1">...</test>  
   </test>  

   <!-- ❌ Error: Case cannot be child of Case -->  
   <test type="Case" name="parent">  
       <test type="Case" name="child">...</test>  
   </test>  

   ```

4. **`Part` only inside `Case`**

   ```
   xml  
   <!-- ✅ Correct -->  
   <test type="Case" name="multiStep">  
       <test type="Part" name="step1">...</test>  
       <test type="Part" name="step2">...</test>  
   </test>  

   <!-- ❌ Error: Part cannot be child of Container -->  
   <test type="Container" name="root">  
       <test type="Part" name="step1">...</test>  
   </test>  

   ```

Test Start Modes
----------------

A test performs its action in one of two ways:

1. **Spring bean method call** --- `<bean>` and `<method>` (with `<arg>` arguments and expected `<result>`).
2. **Inbound message** --- `<inboundMessage type="...">`.

```
xml  
<!-- 1. Bean method call -->  
<test type="Case" name="methodCall">  
    <bean>greetingService</bean>  
    <method>greet</method>  
    <arg>World</arg>  
    <result>Hello, World!</result>  
</test>  

<!-- 2. Inbound message -->  
<test type="Case" name="inboundMessage">  
    <inboundMessage type="KafkaRecord" connection="kafka1" topic="order-in">  
        <key>order-1</key>  
        <value>{"orderId": 1}</value>  
    </inboundMessage>  
    <outboundMessage type="KafkaRecord" connection="kafka1" topic="order-out">  
        <key>order-1</key>  
        <value>{"orderId": 1, "status": "PROCESSED"}</value>  
    </outboundMessage>  
</test>  

```

⚠️ **Important:** `bean`/`method` and `inboundMessage` are **mutually exclusive** start modes. When
`inboundMessage` is present, the framework only sends the message and does not call `bean`/`method`.
The outcome is verified via `<outboundMessage>` and `<diff>`; the message type and its attributes are
described in the corresponding module documentation (Kafka, Redis, Web).

Type Execution Rules
--------------------

| Type        | What it does                                                                                                     |
|-------------|------------------------------------------------------------------------------------------------------------------|
| `Container` | Does nothing; only groups child tests and inherited `init`                                                       |
| `Case`      | Runs the test, or, when it holds `Part`, only groups steps (its own `bean`/`method`/`inboundMessage` is ignored) |
| `Part`      | Always runs the test; cannot have child tests                                                                    |

A `Case` without `Part` and any `Part` must have `bean`/`method` or `inboundMessage`. Otherwise, the test fails with
`Test "<full name>" has no bean method call`.

Structure Validation
--------------------

The framework validates the hierarchy on startup:

| Violation                  | Error text                                                          |
|----------------------------|---------------------------------------------------------------------|
| Root is not `Container`    | `Root <test> must be of type="Container"`                           |
| `Case` outside `Container` | `<test type="Case"> can only be a child of <test type="Container">` |
| `Part` outside `Case`      | `<test type="Part"> can only be a child of <test type="Case">`      |
| Leaf without an action     | `Test "<full name>" has no bean method call`                        |

State and Inheritance
---------------------

### What Happens Between Tests

* Before each `Case`, the declared storage state is restored: the case's `init` and inherited container `init` declarations apply, and application changes from the previous case do not leak into the next one. If there is no storage `init` in the file at all, the framework leaves storages untouched. Within one `Case`, parts share state: changes from previous `Part` nodes are visible to the following ones. `diff` is calculated from the state after `init` is applied.
* At the start of every `Case`, `stubCall` and `webStubCall` counters are reset: the case starts again from the first result. `Part` nodes of one `Case` continue the shared sequence.
* `init` can be declared in any test and is inherited top-down: in a `Container` it applies to the whole subtree, in a `Case` --- to all its `Part`, in a `Part` --- accumulates until the end of the case. See [Initialization](Initialization.md) for details.

### How Inheritance Works

Settings are inherited **top-down** through the hierarchy:

```
xml  
<test type="Container" name="module">  
    <!-- Settings from this container apply to all cases inside -->  
    <init>  
        <!-- Initialization actions -->  
    </init>  
    
    <test type="Case" name="case1">  
        <!-- Settings from parent applied; the case declares its state via init -->  
        <bean>service</bean>  
        <method>test1</method>  
    </test>  
    
    <test type="Case" name="case2">  
        <!-- Settings from parent applied; the case declares its state via init -->  
        <bean>service</bean>  
        <method>test2</method>  
    </test>  
</test>  

```

### `TestCase` Behavior

Each `TestCase`:

1. **Inherits settings** from all parent `Container` (chain to root)
2. **Resets stub counters** before execution
3. **Runs the test or groups `Part`** --- a case with `Part` does not use its own `bean`/`method`/`inboundMessage`

```
xml  
<test type="Container" name="group">  
    <init>  
        <!-- Initialization settings applied to all cases -->  
    </init>  
    
    <test type="Case" name="createOrder">  
        <!-- Settings from parent applied -->  
        <bean>orderService</bean>  
        <method>create</method>  
    </test>  
    
    <test type="Case" name="payOrder">  
        <!-- Settings from parent applied -->  
        <!-- Data from the previous case does not leak: the state is set via init -->  
        <bean>paymentService</bean>  
        <method>pay</method>  
    </test>  
</test>  

```

### `TestPart` Behavior

`TestPart` inside one `TestCase`:

1. **Inherit settings** from parent `Case` and all `Container`; an `init` declared in a `Part` accumulates until the end of the case
2. **Do not get state reset** --- share environment with other `Part`
3. **Execute sequentially** --- each `Part` sees changes from previous ones

```
xml  
<test type="Case" name="multiStepScenario">  
    <!-- Case settings applied once before all Part -->  
    <init>  
        <!-- Initialization settings -->  
    </init>  
    
    <test type="Part" name="step1">  
        <!-- Table cleared before step 1 (from init) -->  
        <bean>orderService</bean>  
        <method>create</method>  
        <!-- After execution: new order exists in table -->  
    </test>  
    
    <test type="Part" name="step2">  
        <!-- Table NOT cleared between steps -->  
        <!-- Sees order created in step 1 -->  
        <bean>paymentService</bean>  
        <method>pay</method>  
    </test>  
    
    <test type="Part" name="step3">  
        <!-- Table NOT cleared between steps -->  
        <!-- Sees order and payment from previous steps -->  
        <bean>deliveryService</bean>  
        <method>ship</method>  
    </test>  
</test>  

```

### `Case` vs `Part` Comparison

| Characteristic                    | `TestCase`                  | `TestPart`                                          |
|-----------------------------------|-----------------------------|-----------------------------------------------------|
| `init` settings inheritance       | From all parents            | From all parents (own `init` --- until end of case) |
| Stub counter reset                | **Yes** (before each case)  | **No** (continue the case sequence)                 |
| Storage state from previous tests | **No** (restored by `init`) | **Yes** (from previous `Part` in the same `Case`)   |
| When to use                       | Standalone scenarios        | Multi-step scenarios with dependencies              |

### Example: When to Use `Case`, When to Use `Part`

**Use separate `Case`** for standalone scenarios; declare the required state in `init`:

```
xml  
<test type="Container" name="orderTests">  
    <init>  
        <!-- Settings applied to all cases -->  
    </init>  
    
    <!-- The case declares the required state via init -->  
    <test type="Case" name="createOrder">  
        <bean>orderService</bean>  
        <method>create</method>  
    </test>  
    
    <test type="Case" name="deleteOrder">  
        <!-- Data from the previous case does not leak; set the state via init -->  
        <bean>orderService</bean>  
        <method>delete</method>  
    </test>  
    
    <test type="Case" name="findOrder">  
        <!-- Data from the previous case does not leak; set the state via init -->  
        <bean>orderService</bean>  
        <method>find</method>  
    </test>  
</test>  

```

**Use `Part`** for dependent steps of one scenario:

```
xml  
<test type="Case" name="fullOrderCycle">  
    <init>  
        <!-- Settings applied once before all Part -->  
    </init>  
    
    <!-- Step 1: creates order -->  
    <test type="Part" name="create">  
        <bean>orderService</bean>  
        <method>create</method>  
    </test>  
    
    <!-- Step 2: uses result from step 1 -->  
    <test type="Part" name="pay">  
        <bean>paymentService</bean>  
        <method>pay</method>  
    </test>  
    
    <!-- Step 3: uses results from steps 1-2 -->  
    <test type="Part" name="ship">  
        <bean>deliveryService</bean>  
        <method>ship</method>  
    </test>  
</test>  

```

Test Attributes
---------------

| Attribute  | Type    | Required              | Description                                               |
|------------|---------|-----------------------|-----------------------------------------------------------|
| `type`     | String  | **Yes**               | Test type: `Container`, `Case`, `Part`                    |
| `name`     | String  | **Yes** (except root) | Test name (displayed in JUnit report, used for filtering) |
| `disabled` | Boolean | No                    | Disable test (`true`/`false`, default `false`)            |

### `disabled` Inheritance

If parent is disabled, all child tests are also skipped:

```
xml  
<test type="Container" name="group" disabled="true">  
    <!-- All tests inside will be skipped -->  
    <test type="Case" name="test1">...</test>  
    <test type="Case" name="test2">...</test>  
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

💡 **Note:** `init`, `before`/`after`, `stubCall` and `diff` are described in [Initialization](Initialization.md),
[Stubs](Stubs.md) and [Storage Changes](Storage-Diff.md).

Examples
--------

### Minimal Test

```
xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <test type="Case" name="minimal">  
        <bean>service</bean>  
        <method>run</method>  
        <result>ok</result>  
    </test>  
</test>  

```

### Nested Containers

```
xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <test type="Container" name="moduleA">  
        <test type="Case" name="scenario1">  
            <bean>serviceA</bean>  
            <method>method1</method>  
        </test>  
        <test type="Case" name="scenario2">  
            <bean>serviceA</bean>  
            <method>method2</method>  
        </test>  
    </test>  
    <test type="Container" name="moduleB">  
        <test type="Case" name="scenario1">  
            <bean>serviceB</bean>  
            <method>method1</method>  
        </test>  
    </test>  
</test>  

```

### Mixed Structure

```
xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <!-- Simple test case -->  
    <test type="Case" name="simpleTest">  
        <bean>service</bean>  
        <method>simple</method>  
        <result>result</result>  
    </test>  
    
    <!-- Container with test group -->  
    <test type="Container" name="complexGroup">  
        <test type="Case" name="multiStep">  
            <test type="Part" name="step1">  
                <bean>service</bean>  
                <method>step1</method>  
            </test>  
            <test type="Part" name="step2">  
                <bean>service</bean>  
                <method>step2</method>  
            </test>  
        </test>  
        <test type="Case" name="anotherSimple">  
            <bean>service</bean>  
            <method>another</method>  
        </test>  
    </test>  
</test>  

```

Test Filtering
--------------

You can run only specific tests by name path from root:

```
java  
@TestFactory  
Stream<DynamicNode> tests() throws Exception {  
    // Run only: Container → "moduleA" → "scenario1"  
    return dynamicTestBuilder.build("tests/all.xml", List.of("moduleA", "scenario1"));  
}  

```

### How Filter Works

Filter selects **path from root** by test names:

```
xml  
<test type="Container">  
    <test type="Container" name="moduleA">  
        <test type="Case" name="scenario1">...</test>  
        <test type="Case" name="scenario2">...</test>  
    </test>  
    <test type="Container" name="moduleB">  
        <test type="Case" name="scenario1">...</test>  
    </test>  
</test>  

```

```
java  
// Run only "moduleA" → "scenario1"  
dynamicTestBuilder.build("tests/all.xml", List.of("moduleA", "scenario1"));  

// Run only "moduleB" → "scenario1"  
dynamicTestBuilder.build("tests/all.xml", List.of("moduleB", "scenario1"));  

// Run the whole "moduleA" subtree (the name list does not have to reach the leaf)  
dynamicTestBuilder.build("tests/all.xml", List.of("moduleA"));  

// Run all (empty filter = all tests)  
dynamicTestBuilder.build("tests/all.xml");  

```

### Full Test Name

The framework forms full test name from all parents:

```
xml  
<test type="Container" name="moduleA">  
    <test type="Case" name="scenario1">  
        <test type="Part" name="step1">...</test>  
    </test>  
</test>  

```

Full name: `"moduleA", "scenario1", "step1"`  
This name is displayed in JUnit reports and used for filtering.

Why This Hierarchy?
-------------------

| Reason                   | Explanation                                                                                   |
|--------------------------|-----------------------------------------------------------------------------------------------|
| **Logical grouping**     | `Container` allows combining related scenarios (by module, functionality, API)                |
| **Partial execution**    | Can run individual branches via name filter in `DynamicTestBuilder.build(path, allowedNames)` |
| **Stub reset**           | Each `Case` starts from the first `stubCall` result; `Part` of one case share the sequence    |
| **Dependent steps**      | `Part` inside `Case` share state --- convenient for multistep scenarios                       |
| **Settings inheritance** | `init` and other settings inherited top-down, reducing duplication                            |
| **Readability**          | Hierarchy reflects business scenario structure (group → scenario → step)                      |
| **Reporting**            | JUnit displays hierarchy in reports, simplifying navigation through results                   |
