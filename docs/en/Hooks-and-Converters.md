# Hooks and Converters (BeforeTest, AfterTest, TestConverter)

[Russian version](../ru/Hooks-and-Converters.md)

> **Scope:** this page covers test lifecycle hooks (`BeforeTest`, `AfterTest`, `TestConverter`). Bytecode-level hooks on
> application methods (`@OnMethodEnter`, `@OnMethodExit`) are described in [Method Hooks](Method-Hooks.md), declarative
> XML hooks `<before>` and `<after>` — in [Initialization](Initialization.md).

## Overview

The framework provides three functional interfaces for extending test behavior:

| Interface       | When called                              | Purpose                                          | Container |
|-----------------|------------------------------------------|--------------------------------------------------|-----------|
| `BeforeTest`    | Before test execution                    | Initialization, state setup, logging             | Yes       |
| `AfterTest`     | After test execution                     | Cleanup, resource release, post-processing       | Yes       |
| `TestConverter` | After test execution, before comparison  | Transform test data for comparison               | No        |

`BeforeTest`, `AfterTest` and `TestConverter` are Spring beans. They are called for every tree node (`Container`,
`TestCase`, `TestPart`) except disabled ones (`disabled`).

`TestConverter` is called only for executable leaves — a `TestCase` without parts and every `TestPart`. A `TestCase`
with parts is treated as a container, so the converter runs for each of its `Part`s.

Hooks are not inherited from parent nodes (unlike `init`). Execution order is set by `@Order` (`Ordered`), or by the
order of bean registration in the context when absent.

Hooks do not change the expected result: `assertion.setExpected()` runs before `BeforeTest`, and comparison runs before
`AfterTest`. Use `TestConverter` to normalize data.

## BeforeTest

Functional interface for executing code before a test:

```java
@FunctionalInterface
public interface BeforeTest {
    void before(Test test) throws Exception;
}
```

Example:

```java
@Configuration
static class Config {

    @Bean
    BeforeTest logTestStart() {
        return test -> log.info("Before: {}", test.getFullName());
    }

    @Bean
    BeforeTest clearTables() {
        return test -> {
            jdbcTemplate.update("DELETE FROM users");
            jdbcTemplate.update("DELETE FROM orders");
        };
    }
}
```

Multiple `BeforeTest` beans execute sequentially; the order is set by `@Order`:

```java
@Configuration
static class OrderedConfig {

    @Bean
    @Order(1)
    BeforeTest first() {
        return test -> System.out.println("First: " + test.getFullName());
    }

    @Bean
    @Order(2)
    BeforeTest second() {
        return test -> System.out.println("Second: " + test.getFullName());
    }
}
```

## AfterTest

Functional interface for executing code after a test:

```java
@FunctionalInterface
public interface AfterTest {
    void after(Test test) throws Exception;
}
```

Example:

```java
@Configuration
static class Config {

    @Bean
    AfterTest logTestEnd() {
        return test -> log.info("After: {}", test.getFullName());
    }

    @Bean
    AfterTest cleanupResources() {
        return test -> Files.deleteIfExists(Path.of("/tmp/test-" + test.getFullName()));
    }
}
```

## TestConverter

Functional interface for transforming test data before comparison:

```java
@FunctionalInterface
public interface TestConverter {
    void convert(Test test) throws Exception;
}
```

Example:

```java
@Configuration
static class Config {

    @Bean
    TestConverter trimStrings() {
        return test -> {
            if (test.getResult() instanceof String) {
                test.setResult(((String) test.getResult()).trim());
            }
        };
    }

    @Bean
    TestConverter normalizeBigDecimal() {
        return test -> {
            if (test.getResult() instanceof BigDecimal) {
                test.setResult(((BigDecimal) test.getResult()).stripTrailingZeros());
            }
        };
    }

    @Bean
    TestConverter sortStrings() {
        return test -> {
            if (test.getResult() instanceof List<?> list) {
                test.setResult(list.stream()
                        .sorted(Comparator.comparing(Object::toString))
                        .toList());
            }
        };
    }
}
```

### Test.custom

The `Test.custom` field stores additional readable data about the test. Add entries with `test.addCustom(key, value)`;
keys are kept in a `TreeMap`, so they are written to XML in alphabetical order.

| Problem                                                | Solution via `custom`         |
|--------------------------------------------------------|-------------------------------|
| Complex objects in `result` are hard to read in XML    | Add a brief description       |
| Need metadata for debugging                            | Store it in `custom`          |
| Additional information needed for a report             | Add it to `custom`            |

```java
@Bean
TestConverter addReadableCustomData() {
    return test -> {
        if (test.getResult() instanceof ComplexObject obj) {
            test.addCustom("readableSummary", obj.toSummaryString());
            test.addCustom("itemCount", obj.getItems().size());
        }
    };
}
```

The XML form looks like this (`Integer` values carry a type; strings have none):

```xml
<test type="Case" name="complexTest">
    <bean>service</bean>
    <method>run</method>
    <result type="ComplexObject">
        ...
    </result>
    <custom>
        <itemCount type="Integer">5</itemCount>
        <readableSummary>Order created with 5 items</readableSummary>
    </custom>
</test>
```

### Converter Execution Order

If multiple `TestConverter` beans are registered, they execute sequentially; the order is set by `@Order`:

```java
@Configuration
static class Config {

    @Bean
    @Order(1)
    TestConverter trim() {
        return test -> test.setResult(((String) test.getResult()).trim());
    }

    @Bean
    @Order(2)
    TestConverter lowerCase() {
        return test -> test.setResult(((String) test.getResult()).toLowerCase());
    }
}
```

Result: `trim()` → `toLowerCase()`.

## Complete Test Lifecycle Diagram

```
┌─────────────────────────────────────────────────────────────┐
│                    TestExecutor.before()                    │
│  ├── assertion.setExpected(test)                            │
│  ├── testMessages.reset(), waitCompletion.start()           │
│  ├── test.before()                                          │
│  │   ├── initializationService.beforeTest()                 │
│  │   └── BeforeTest.before() ← Container, Case, Part        │
│  ├── waitCompletion.waitCompletion()                        │
│  └── testDataStorages.prepareForTest()                      │
└─────────────────────────────────────────────────────────────┘
                            ↓
┌─────────────────────────────────────────────────────────────┐
│        TestExecutor.runTest() (executable leaves)           │
│  ├── waitCompletion.start()                                 │
│  ├── StubAnswer.enable()                                    │
│  │   ├── testMessages.send() or executeMethod()             │
│  │   └── waitCompletion.waitCompletion()                    │
│  ├── testMessages.pollMessages()                            │
│  ├── testDataStorages.getDiff()                             │
│  ├── TestConverter.convert() ← leaves only                  │
│  └── assertion.assertTestsEquals()                          │
└─────────────────────────────────────────────────────────────┘
                            ↓
┌─────────────────────────────────────────────────────────────┐
│                    TestExecutor.after()                     │
│  ├── test.after()                                           │
│  │   ├── initializationService.afterTest()                  │
│  │   ├── AfterTest.after() ← Container, Case, Part          │
│  │   └── assertion.afterTests() ← root only                 │
└─────────────────────────────────────────────────────────────┘
```

## Hook Execution Order

For the tree:

```xml
<test type="Container">
    <test type="Container" name="#2">
        <test type="Case" name="#2#2">
            <test type="Part" name="#2#2#1">...</test>
            <test type="Part" name="#2#2#2">...</test>
        </test>
    </test>
</test>
```

hooks are called in this order:

```
before root          ← Container (root)
before #2            ← Container (nested)
before #2#2          ← TestCase
before #2#2#1        ← TestPart
#2#2#1               ← test execution (Case/Part only)
after #2#2#1         ← TestPart
before #2#2#2        ← TestPart
#2#2#2               ← test execution (Case/Part only)
after #2#2#2         ← TestPart
after #2#2           ← TestCase
after #2             ← Container (nested)
after root           ← Container (root)
afterTests root      ← Assertion (root only)
```

## Hooks vs init

| Characteristic               | BeforeTest/AfterTest/TestConverter | init (TestInit)                    |
|------------------------------|------------------------------------|------------------------------------|
| **Type**                     | Spring beans                       | XML configuration                  |
| **Inheritance**              | **No** (executed for all)          | **Yes** (inherited top-down)       |
| **Execution for Container**  | Yes                                | Yes                                |
| **Execution for Case**       | Yes                                | Yes                                |
| **Execution for Part**       | Yes                                | Yes                                |
| **State reset**              | No (depends on code)               | Yes (before each Case)             |
| **When to use**              | Logging, cleanup, transformation   | Data initialization, table cleanup |

## Practical Example

### Configuration with Hooks and Converters

```java
package com.example.config;

import io.github.dimkich.integration.testing.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class TestHooksConfig {

    private final JdbcTemplate jdbcTemplate;

    public TestHooksConfig(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Bean
    BeforeTest logAllTests() {
        // Executed for Container, Case, Part
        return test -> System.out.println("Before: " + test.getFullName()
                + " (type=" + test.getScope() + ")");
    }

    @Bean
    BeforeTest clearTables() {
        return test -> {
            jdbcTemplate.update("DELETE FROM orders");
            jdbcTemplate.update("DELETE FROM users");
        };
    }

    @Bean
    AfterTest logAllTestsEnd() {
        return test -> System.out.println("After: " + test.getFullName());
    }

    @Bean
    TestConverter normalizeResult() {
        // Executed only for executable leaves
        return test -> {
            if (test.getResult() instanceof String) {
                test.setResult(((String) test.getResult()).trim().replaceAll("\\s+", " "));
            }
            if (test.getResult() instanceof Order order) {
                test.addCustom("orderId", order.getId());
                test.addCustom("itemCount", order.getItems().size());
            }
        };
    }
}
```

### XML Test

```xml
<?xml version='1.1' encoding='UTF-8'?>
<test type="Container">
    <test type="Case" name="createOrder">
        <bean>orderService</bean>
        <method>create</method>
        <arg>ORDER-123</arg>
        <result type="Order">
            <id>ORDER-123</id>
            <status>CREATED</status>
        </result>
        <custom>
            <itemCount type="Integer">1</itemCount>
            <orderId>ORDER-123</orderId>
        </custom>
    </test>
</test>
```

### Test Class

```java
package com.example;

import com.example.config.TestHooksConfig;
import io.github.dimkich.integration.testing.*;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.stream.Stream;

@IntegrationTesting
@SpringBootTest
@Import(TestHooksConfig.class)
public class OrderIntegrationTest {

    private final DynamicTestBuilder dynamicTestBuilder;

    public OrderIntegrationTest(DynamicTestBuilder dynamicTestBuilder) {
        this.dynamicTestBuilder = dynamicTestBuilder;
    }

    @TestFactory
    Stream<DynamicNode> tests() throws Exception {
        return dynamicTestBuilder.build("tests/order.xml");
    }
}
```

## Common Problems

### Hooks Executed for Container

**Cause:** hooks are expected not to run for containers.

**Solution:**

* This is normal behavior: `BeforeTest` and `AfterTest` run for all node types, including `Container`.
* If a hook is not called, check bean registration in the Spring context.

### TestConverter Not Called for Container

**Cause:** the converter is expected to run for all tests.

**Solution:**

* `TestConverter` is not called for `Container` by design.
* Containers have no data (`result`, `args`) to transform.
* Use `BeforeTest`/`AfterTest` for container-level logic.

### Hooks Executed in the Wrong Order

**Cause:** bean order is not specified.

**Solution:**

* Use `@Order` to set the execution order explicitly.
* Without `@Order`, the order is the bean registration order.

### TestConverter Not Applied

**Cause:** the converter is registered incorrectly or runs for a container.

**Solution:**

* Make sure `TestConverter` is a bean in the Spring context.
* Check that the node is an executable leaf (a `TestCase` without parts or a `TestPart`).

### Settings Not Inherited in Hooks

**Cause:** hooks do not participate in settings inheritance.

**Solution:**

* For inheritable settings, use `init` in XML.
* Hooks execute the same way for all tree nodes regardless of hierarchy.

## Recommendations

1. **BeforeTest** — use for:
   * state cleanup (DB, files, cache) — runs for Container, Case, Part;
   * test data setup;
   * test start logging (including containers).
2. **AfterTest** — use for:
   * resource cleanup — runs for Container, Case, Part;
   * result logging (including containers);
   * sending metrics and notifications.
3. **TestConverter** — use for:
   * data normalization before comparison — executable leaves only;
   * removing unstable fields (timestamp, id);
   * masking sensitive data;
   * adding readable data to `Test.custom`.
4. **Avoid** in hooks:
   * complex business logic;
   * network calls;
   * long-running operations.
5. **Remember:** `BeforeTest` and `AfterTest` run for **all** nodes (Container, Case, Part), `TestConverter` — only
   for `TestCase` without parts and `TestPart`. Hooks are Spring beans; they are **not inherited**.
