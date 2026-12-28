@MockJavaTime Documentation
===========================

[Russian version](../ru/MockJavaTime.md)

Overview
--------

**@MockJavaTime** is an annotation for integration testing that allows deterministic mocking of the Java Time API. When
this annotation is used, calls to Java Time API classes (such as `Clock`, `Instant`, `LocalDateTime`) return
predictable, test-controlled values instead of relying on the real system time.  
Time is configured via XML test configuration using the `<init type="DateTimeInit">` element.

Usage
-----

### Connection

To activate time mocking, add the `@MockJavaTime` annotation to the test class:

```java  
@MockJavaTime  
@SpringBootTest  
public class MyTimeSensitiveTest {  
    // tests with mocked time  
}  

```

The annotation is meta-annotated with `@IntegrationTesting`, so a separate `@IntegrationTesting` on the class is not needed.

### Time Setup

Time is set in the test XML file inside the `<init>` element with the attribute `type="DateTimeInit"`. There are two
ways to manage time:

1. **Absolute time** (`dateTime`) --- setting a specific date and time.
2. **Time shift** (`addDuration`) --- adding a duration to the base time. A base `dateTime` must be defined in the
   current or an enclosing scope; `addDuration` without a base is an error.

Annotation Attributes
---------------------

| Attribute        | Type       | Description                                                                                   | Default Value      |
|------------------|------------|-----------------------------------------------------------------------------------------------|--------------------|
| `value()`        | `String[]` | Prefixes of class/package names for which `System.currentTimeMillis()` calls should be mocked | `{}` (empty array) |

### Details of the `value()` Attribute

Each value is a prefix of the fully qualified class name; matching is by the start of the name. So
`"com.example"` also catches `com.example2.Foo`; to match a package boundary, include the dot: `"com.example."`.

* `"com.example."` --- all classes in the `com.example` package tree
* `"com.example.service.TimeService"` --- that class and its inner classes

Among classes with a matching name, only those whose bytecode directly calls `System.currentTimeMillis()` are instrumented.

**Usage Example:**

```java  
@MockJavaTime({  
    "com.example.myapp",          // whole package hierarchy  
    "org.thirdparty.lib.Client"   // concrete class and its inner classes  
})  
public class MyTimeSensitiveTest {  
    // tests with mocked time  
}  

```

**When to use `value()`:**

| Scenario                                          | Configuration                            |
|---------------------------------------------------|------------------------------------------|
| Mocking only Java Time API                        | `@MockJavaTime` (without parameters)     |
| Mocking `System.currentTimeMillis()` in your code | `@MockJavaTime("com.myapp")`             |
| Mocking in a third-party library                  | `@MockJavaTime("org.thirdparty.lib")`    |
| Mocking a specific class                          | `@MockJavaTime("com.myapp.TimeService")` |

⚠️ **Important:** The `value()` attribute is only needed if you want to mock `System.currentTimeMillis()` calls in user
code or third-party libraries. For standard Java Time API mocking (`Clock`, `Instant`, `LocalDateTime`, etc.), it is
sufficient to use `@MockJavaTime` without parameters.

### Time in Docker Containers

`@MockJavaTime` moves the clock inside the JVM. To make a Docker container system clock follow the
test's virtual time, enable `faketime` in the `container` block of the connection:

```yaml
integration:
  testing:
    redis:
      connections:
        redissonConnectionFactory:
          container:
            faketime: true
```

The framework starts a shared `libfaketime-server` container on the first container with `faketime: true`
(it is stopped at the end of the session), copies the libfaketime library into such containers and synchronizes
their system time with the test's virtual time. The server acknowledges an update only after the shared timestamp
file has been atomically replaced, so once `DateTimeInit` returns the containers already observe the new time.

Time setters are applied before storage setters: a Redis TTL purge runs with the container already
at the new time and publishes `expired`/`hexpired`. See
[TTL & Time Shift](redis/TTL-Time-Shift.md) for details.

`faketime` is enabled per container and works only with Docker containers: an external service
(`container.enabled: false`) receives no instrumentation. The flag is incompatible with
`reuse-container`.

Standard Usage Scenario
-----------------------

**Recommended approach:** Set a fixed time once in the root container and do not change it in child tests.

```xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <!-- Set time once for all tests -->  
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>  
    
    <test type="Case" name="test1">  
        <bean>myService</bean>  
        <method>doSomething</method>  
        <result>ok</result>  
    </test>  
    
    <test type="Case" name="test2">  
        <bean>myService</bean>  
        <method>doSomethingElse</method>  
        <result>ok</result>  
    </test>  
</test>  

```

**When to deviate from the standard scenario:**

| Situation                               | Solution                                 |
|-----------------------------------------|------------------------------------------|
| Tests require different times           | Use `dateTime` in specific `TestCase`    |
| Need to check state evolution over time | Use `addDuration` in `TestPart`          |
| Test depends on real time               | Do not use `@MockJavaTime` for this test |

Usage Examples
--------------

### Example 1: Test with Fixed Time (Standard Scenario)

```xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <!-- Time is set once for all tests -->  
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>  
    
    <test type="Case" name="fixed time">  
        <bean>dateTimeService</bean>  
        <method>getDateTime</method>  
        <result type="ZonedDateTime">2025-01-01T00:00:00Z</result>  
    </test>  
</test>  

```

### Example 2: Time Progression in Tests

Using `addDuration` to shift time relative to the previous state or base time.

```xml  
<?xml version='1.1' encoding='UTF-8'?>  
<test type="Container">  
    <!-- Base time initialization for the container -->  
    <init type="DateTimeInit" dateTime="2025-01-01T00:00:00Z"/>  
    
    <test type="Case" name="simple increment">  
        <!-- Shift by 1 minute for all Parts inside this case -->  
        <init type="DateTimeInit" applyTo="TestPart" addDuration="PT1M"/>  
        
        <test type="Part" name="step 1">  
            <bean>dateTimeService</bean>  
            <method>getDateTime</method>  
            <result type="ZonedDateTime">2025-01-01T00:01:00Z</result>  
        </test>  
        <test type="Part" name="step 2">  
            <bean>dateTimeService</bean>  
            <method>getDateTime</method>  
            <result type="ZonedDateTime">2025-01-01T00:02:00Z</result>  
        </test>  
    </test>  
</test>  

```

### Example 3: Combined Usage

An absolute time can be overridden in a specific part; the next `addDuration` is calculated from the
new value. A full example with an override is in [Test Initialization](Initialization.md).

Supported Java Time Classes
---------------------------

With `@MockJavaTime` the following classes return virtual time:

| Class                     | Description                                                       |
|---------------------------|-------------------------------------------------------------------|
| `java.time.Clock`         | System `Clock` implementations (`systemUTC`, `systemDefaultZone`) |
| `java.time.Instant`       | `Instant.now()`                                                   |
| `java.time.LocalDateTime` | `LocalDateTime.now()`                                             |
| `java.time.ZonedDateTime` | `ZonedDateTime.now()`                                             |
| `java.util.Date`          | `new Date()`                                                      |
| `java.util.Calendar`      | `Calendar.getInstance()`                                          |
| `java.util.TimeZone`      | Default time zone (offset from `dateTime`)                        |

Lifecycle
---------

* **Initialization:** instrumentation is installed before the Spring context is created; mocking applies while a
  test is running (method call, message send) and in `<before>` hooks. `BeforeTest`/`AfterTest` beans, `TestConverter`
  and result comparison see real time.
* **Reset:** after all tests in the class finish, mocking is removed and classes return to their original behaviour.
* **Isolation:** time settings from `<init>` are applied by the test hierarchy (Container → Case → Part). Leaving a
  `Case` restores the time of the enclosing scope (usually the `Container`); declarations in a `Part` accumulate until
  the end of the case.

Duration Format
---------------

The `addDuration` attribute uses the standard ISO-8601 format:

* `PT1M` --- 1 minute
* `PT1H` --- 1 hour
* `P1D` --- 1 day
* `PT30S` --- 30 seconds

Troubleshooting
---------------

### `System.currentTimeMillis()` is not mocked

**Cause:** by default only JDK classes are intercepted; in your code and third-party libraries
`System.currentTimeMillis()` uses the real clock.
**Solution:** list packages or classes in `value()`:

```java  
@MockJavaTime({"com.myapp.service", "org.thirdparty.lib"})  
public class MyTest {  
    // ...  
}  

```

### `NullPointerException` when accessing time

**Cause:** the class has `@MockJavaTime` but no virtual time is set: there is no `DateTimeInit` with `dateTime`
in the current or enclosing scope.
**Solution:** add `<init type="DateTimeInit" dateTime="..."/>` to the root `Container` (or to a container that
groups the tests).

Recommendations
---------------

1. **Use `@MockJavaTime` without parameters** for standard Java Time API mocking.
2. **Set time in the root Container** --- this is the standard scenario that covers most use cases.
3. **Use `value()` only when necessary** for mocking `System.currentTimeMillis()` in your code or third-party libraries.
4. **Use `addDuration` for time progression** inside multistep tests (`TestPart`).
5. **Enable `container.faketime` for container-dependent tests** — synchronizes container system clocks with the JVM virtual time.
6. **Remember that `value()` is a name prefix:** `com.app` also intercepts `com.app2`; include the dot
   (`com.app.`) for a package boundary.
7. **Do not use `<stubCall>` for time** --- use `@MockJavaTime` and `DateTimeInit` for time management.
