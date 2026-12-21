Stubs in Integration Tests (StubBean, StubConstruction, StubStaticMethods)
==============================================================================

Overview
--------

The framework provides three annotations for configuring stubs based on Mockito:

| Annotation           | Purpose                 | Scope                                                |
|----------------------|-------------------------|------------------------------------------------------|
| `@StubBean`          | Stubbing Spring beans   | Bean instances in the context                        |
| `@StubConstruction`  | Stubbing constructors   | Any objects created through constructors (not beans) |
| `@StubStaticMethods` | Stubbing static methods | Static methods of classes                            |

All annotations:

* Are applied at the test class level
* Support repetition (repeatable)
* Integrate with the `StubCall` system for configuring expected calls in XML

StubBean
------------

### Description

Stubs or creates a spy for a **Spring bean** by name or type.

```
java  
@Inherited  
@Target(TYPE)  
@Retention(RUNTIME)  
@Repeatable(StubBean.List.class)
public @interface StubBean {
    String name() default "";                    // Bean name in Spring context  
    Class<?> stubClass() default Null.class;     // Bean type (if name not specified)
    String stubClassName() default "";           // FQN of type (alternative to stubClass)
    String[] methods() default {};               // Specific methods to stub
    boolean spy() default false;                 // Use spy instead of stub
    boolean cloneArgsAndResult() default false;  // Deep clone arguments/results  
}  

```

### When to Use

**Use `@StubBean` when you need to stub a Spring bean:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubBean(name = "paymentService")
public class OrderTest {  
    // paymentService will be replaced with a stub
}  

```

### Usage Examples

**Stubbing a bean by name:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubBean(name = "paymentService")
public class OrderTest {  
    // paymentService will be replaced with a stub
}  

```

**Multiple stubs:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubBean(name = "emailService")
@StubBean(name = "smsService", spy = true)
public class NotificationTest {  
    // emailService --- stub, smsService --- spy
}  

```

**Spy for a bean by type:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubBean(stubClass = UserService.class, spy = true)
public class UserTest {  
    // All beans of type UserService will be spies  
}  

```

### When to Use Spy

`spy = true` is used when you need to **sometimes execute the real method and sometimes not** :

```
java  
@StubBean(name = "paymentService", spy = true)

```

**Typical scenarios:**

* Throwing exceptions under certain conditions
* Partially preserving real logic
* Verifying calls while maintaining behavior

**Important:** You can also specify specific methods in stubs via `methods = {...}`. Spy is not needed just to limit
stubbed methods.

### Behavior

| Parameter                   | Default Value                    | Effect                                                 |
|-----------------------------|----------------------------------|--------------------------------------------------------|
| `spy = false`               | Full stubbing                    | Methods don't execute unless specified in `<stubCall>` |
| `spy = true`                | Spy mode                         | Real methods execute unless overridden                 |
| `cloneArgsAndResult = true` | Arguments and results are cloned | Avoids side effects from shared references             |

StubConstruction
-------------------

### Description

Stubs constructor calls of the specified class.

```
java  
@Inherited  
@Target(TYPE)  
@Retention(RUNTIME)  
@Repeatable(StubConstruction.List.class)
public @interface StubConstruction {
    String name() default "";                    // Logical configuration name  
    Class<?> stubClass() default Null.class;     // Class for constructor stubbing
    String stubClassName() default "";           // FQN of class (alternative to stubClass)
    String[] methods() default {};               // Constructor signatures (optional)  
    boolean spy() default false;                 // Spy for created instances  
    boolean cloneArgsAndResult() default false;  // Clone arguments/results  
}  

```

### When to Use

**Use `@StubConstruction` when you need to stub objects that are not Spring beans:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubConstruction(stubClass = ExternalApiClient.class)
public class ApiTest {  
    // new ExternalApiClient(...) will return a stub instead of real object
}  

```

**Suitable for any object created through a constructor:**

* DTOs and data models
* External service clients
* Utility classes
* Any POJOs created via `new`

### Usage Examples

**Stubbing all constructors of a class:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubConstruction(stubClass = ExternalApiClient.class)
public class ApiTest {  
    // new ExternalApiClient(...) will return a stub instead of real object
}  

```

**Spy for created instances:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubConstruction(stubClass = Order.class, spy = true)
public class OrderTest {  
    // new Order(...) will create a real object but wrap it in a spy  
}  

```

### When to Use stubClassName

`stubClassName` is useful when the class is **not directly accessible** :

* Private classes
* Internal classes
* Classes without direct access in test classpath

```
java  
@StubConstruction(stubClassName = "com.example.internal.PrivateClass")

```

### How It Works

1. Mockito intercepts constructor calls via `Mockito.mockConstruction()`
2. A stub/spy is created instead of the real instance
3. `StubConstructionAnswer` maintains the stub → original object mapping for spy mode
4. Method calls on the stub are handled via `StubAnswer`

StubStaticMethods
--------------

### Description

Stubs static methods of the specified class.

```
java  
@Inherited  
@Target(TYPE)  
@Retention(RUNTIME)  
@Repeatable(StubStaticMethods.List.class)
public @interface StubStaticMethods {
    String name() default "";                    // Logical configuration name  
    Class<?> stubClass() default Null.class;     // Class for static stubbing
    String stubClassName() default "";           // FQN of class (alternative to stubClass)
    String[] methods() default {};               // Specific static methods  
    boolean spy() default false;                 // Spy instead of full stub
    boolean cloneArgsAndResult() default false;  // Clone arguments/results  
}  

```

### When to Use

**Use `@StubStaticMethods` for stubbing static methods of utility classes:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubStaticMethods(stubClass = IdGenerator.class, methods = {"generate"})
public class OrderTest {  
    // IdGenerator.generate() will be intercepted  
}  

```

**Typical use cases:**

* Utility classes with static methods (IdGenerator, CryptoUtils, Validators)
* Static factories
* Helper classes for file, network, database operations
* Random value generators (except time)

### Usage Examples

**Stubbing a static method of a utility class:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubStaticMethods(stubClass = IdGenerator.class, methods = {"generate"})
public class OrderTest {  
    // IdGenerator.generate() will return value from <stubCall>
}  

```

**Stub for crypto utilities:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubStaticMethods(stubClassName = "com.example.utils.CryptoHelper")
public class CryptoTest {  
    // All static methods of CryptoHelper will be stubbed
}  

```

**Multiple static stubs:**

```
java  
@IntegrationTesting  
@SpringBootTest  
@StubStaticMethods(stubClass = IdGenerator.class, methods = {"generate"})
@StubStaticMethods(stubClass = Validators.class, methods = {"isValid"})
public class ValidationTest {  
    // Both static classes will be stubbed
}  

```

### When to Use stubClassName

`stubClassName` is useful when the class is **not directly accessible** :

* Private classes
* Internal classes
* Classes without direct access in test classpath

```
java  
@StubStaticMethods(stubClassName = "com.example.internal.InternalUtils")

```

### Features

* Uses `Mockito.mockStatic()` for interception
* Requires ByteBuddy for class instrumentation
* Static stubs are active only within the test scope

⚠️ **Important:** For stubbing time, use `@MockJavaTime` and `NowSetter`, not `<stubCall>`
for `System.currentTimeMillis()`.

Integration with XML Tests
--------------------------

Stubs are configured via the `<stubCall>` element in the test file:

```
xml  
<test type="Case" name="withStub">
    <bean>orderService</bean>  
    <method>create</method>  
    <arg>ORDER-123</arg>  
    
    <!-- Expected stub call -->
    <stubCall name="paymentService" method="charge">
        <arg>ORDER-123</arg>  
        <arg type="BigDecimal">100.00</arg>  
        <!-- Expected result -->  
        <result type="PaymentResult">  
            <status>SUCCESS</status>  
        </result>  
        <!-- Or expected exception -->  
        <!-- <result type="PaymentException">Error</result> -->  
    </stubCall>
    
    <result type="Order">  
        <id>ORDER-123</id>  
        <status>CREATED</status>  
    </result>  
</test>  

```

### stubCall Inheritance

`<stubCall>` elements **inherit up the test hierarchy** . This allows you to move frequently used stubs to the
container level or even root:

```
xml  
<test type="Container">  
    <!-- Common stubs for all tests in this container -->
    <stubCall name="IdGenerator" method="generate">
        <result>ID-001</result>  
        <result>ID-002</result>  
        <result>ID-003</result>  
    </stubCall>
    
    <test type="Case" name="test1">  
        <bean>service1</bean>  
        <method>run</method>  
        <!-- IdGenerator.generate() will return values from parent stubCall -->
    </test>  
    
    <test type="Case" name="test2">  
        <bean>service2</bean>  
        <method>run</method>  
        <!-- IdGenerator.generate() will return values from parent stubCall -->
    </test>  
</test>  

```

**stubCall search** goes from the current test up to the root --- the first match by `name`/`method`/`args` is used.

### Removing Unused stubCalls

When a test file is updated, unused `<stubCall>` declarations are removed from leaf tests: a `Part` or a `Case`
without nested parts. Container tests and cases with parts keep their `<stubCall>` declarations because nested tests
may use them.

A call is considered used if it was matched during test execution (including calls with `disabled="true"`) or if it
was recorded after a real method invocation.

### stubCall Attributes

| Attribute    | Description                                                                                                    |
|--------------|----------------------------------------------------------------------------------------------------------------|
| `name`       | Stub name (matches `name` in annotation or bean name)                                                          |
| `method`     | Method name to intercept                                                                                       |
| `disabled`   | Do not apply `<result>` or change arguments: arguments are not checked, the real method is always called       |
| `anyArgs`    | Do not check arguments, but apply `<result>` as usual                                                          |
| `repeatLast` | Repeat the last `<result>` and the last `<argChange>` in every queue forever; without the attribute they cycle |

If both `disabled` and `anyArgs` are set, `disabled` wins: the real method is called without applying a result.

### Elements Inside stubCall

| Element       | Description                                                                                         |
|---------------|-----------------------------------------------------------------------------------------------------|
| `<arg>`       | Expected call argument; `any="true"` matches any value at this position                             |
| `<argChange>` | New content of a call argument; `index` is the zero-based argument number, `type` is the value type |
| `<result>`    | Expected result: `Throwable` is thrown, `CallRealMethod` calls the real method, others returned     |

Exceptions with a `(String)` or no-arg constructor are restored from `<message>`; for an exception with only a `(Throwable)` constructor, the message is wrapped in a cause whose `toString()` returns it, so `<message>` stays stable.

### Result Sequence

If multiple `<result>` are specified, they are returned in sequence:

```
xml  
<stubCall name="counter" method="next">
    <result type="Integer">1</result>  
    <result type="Integer">2</result>  
    <result type="Integer">3</result>  
</stubCall>

```

First call to `counter.next()` returns `1`, second returns `2`, third returns `3`, then the cycle repeats.

At the start of every `Case` the result counter is reset, so the first call in a new case returns the first result again. Inside one case all `Part` elements continue the shared sequence; if several steps must share one sequence, define them as `Part` elements of one `Case`.

With `repeatLast="true"` the last result repeats forever:

```
xml
<stubCall name="counter" method="next" repeatLast="true">
    <result type="Integer">1</result>
    <result type="Integer">2</result>
</stubCall>
```

Calls return `1`, `2`, `2`, `2`, ... .

### Changing Call Arguments (`argChange`)

The `<argChange>` element changes the **content** of an already passed argument in place without
replacing the reference. Supported types are `byte[]`, `List`, `Set` and `Map`. The `index`
attribute is the zero-based argument number, and `type` is the type of the new value in the regular
test data format:

```xml
<stubCall name="cryptoService" method="digest">
    <arg type="byte[]">AQID</arg>
    <arg type="byte[]"/>
    <argChange index="1" type="byte[]">BAUG</argChange>
    <result type="Integer">3</result>
    <result type="Integer">2</result>
</stubCall>
```

Rules:

- For `byte[]`, the value prefix is copied; the new array cannot be longer than the passed buffer,
  and the buffer tail is preserved.
- For `List`, `Set` and `Map`, the content is replaced completely. An empty typed tag clears the
  collection or map: `<argChange index="0" type="ArrayList"/>`.
- A `List` accepts only a list, a `Set` only a set, and a `Map` only a map.
- One `<argChange>` for an `index` is applied on every call. Multiple `<argChange>` elements with the
  same `index` form a queue: the next entry is taken on each call. Queues for different `index`
  values are independent. Without `repeatLast` queues cycle; with `repeatLast="true"` the last entry
  of every queue repeats. The call counter is shared with `<result>`.
- `<arg>` matching uses the call arguments **before** applying `<argChange>`. If the caller reuses
  an already changed object, the next call passes its new content.
- `disabled="true"` also disables `<argChange>`: arguments are not changed and the real method is called.
- The change is applied before returning, throwing, or calling the real method, so `CallRealMethod`
  sees the already changed argument.
- Immutable collections and maps (`List.of`, `Set.of`, `Map.of`, `Collections.unmodifiable*`) cannot
  be changed in place and fail with `IllegalStateException`. An invalid `index`, a `null` value or a
  type mismatch fail with `IllegalArgumentException` with the stub context.

In JSON the value is stored as a regular `value` property:

```json
{"index": 1, "value": ["byte[]", "BAUG"]}
```

Format limitation: a `Map` key named `index` in XML conflicts with the `<argChange index="...">`
attribute and is not supported.

### Calling the Real Method (`CallRealMethod`)

To call the real method instead of returning a value or throwing an exception, use the result marker:

```
xml
<stubCall name="sizamLetterSender" method="send" anyArgs="true" repeatLast="true">
    <result type="IllegalStateException">
        <message>simulated broker outage</message>
    </result>
    <result type="CallRealMethod"/>
</stubCall>
```

The first call fails with the configured exception, and all following calls go to the real method.
`CallRealMethod` works both for `spy = true` and for a regular stub.

- The value returned by the real method is returned to the caller.
- An exception thrown by the real method propagates unchanged.
- The real method result is not recorded into `<result>` and does not change the stored baseline.

### Argument Wildcard (`anyArgs`)

With `anyArgs="true"` the stub matches by `name` and `method` only, without checking call arguments:

```
xml
<stubCall name="sizamLetterSender" method="send" anyArgs="true">
    <result>sent</result>
</stubCall>
```

This is useful for arguments that are inconvenient to describe in XML, for example Avro messages.

For a wildcard in a single position use `<arg any="true"/>`; the other arguments are still compared as usual:

```
xml
<stubCall name="sender" method="send">
    <arg>ORDER-123</arg>
    <arg any="true"/>
    <result>sent</result>
</stubCall>
```

Do not confuse it with `disabled="true"`: `anyArgs` disables only argument comparison and applies `<result>`,
while `disabled` disables the stub itself and calls the real method. Search still goes from the current test
up to the root and uses the first matching `name`/`method`/`args`; narrower `stubCall` entries should be placed
before a wildcard.

### Custom Argument Comparison

For complex types, register custom comparison in `TestSetupModule`:

```
java  
@Configuration  
public class TestConfig {  
    @Bean  
    TestSetupModule testSetupModule() {  
        return new TestSetupModule()  
            .addEqualsForType(MyComplexType.class, (a, b) -> a.getId().equals(b.getId()));  
    }  
}  

```

How Stubs Work
--------------

### Call Handling Order

```
Method call on stub
    ↓
Matching stubCall with disabled="true"? → real method is called, arguments are ignored
    ↓
Search for stubCall by name/method/args (args are skipped with anyArgs; including parent tests)
    ├── Found → apply the current <argChange> (cycled or with repeatLast):
    │            take the current <result> (cycled or with repeatLast):
    │            Throwable → throw;
    │            CallRealMethod → call the real method;
    │            otherwise → return the value
    └── Not found → depending on settings:
                    call the real method / return a deep stub / fail with "no expected call"
```

Common Problems
---------------

### Stub Not Applied

**Cause:** Mismatch of name or type in annotation and configuration.  
**Solution:**

```
java  
// ✅ Correct: name matches @Bean or @Component  
@StubBean(name = "myService")

// ❌ Error: name doesn't match  
@StubBean(name = "wrongName")

```

### Stub Name Conflict

**Cause:** Multiple stubs with the same `name`.
**Solution:**

```
java  
// ✅ Use unique names  
@StubBean(name = "paymentServiceV1")
@StubBean(name = "paymentServiceV2")

```

### Arguments Don't Match During Comparison

**Cause:** Argument comparison in `StubCall` uses recursive AssertJ comparison.
**Solution:**

* Ensure argument types match
* For complex objects, register custom comparison in `TestSetupModule`:

```
java  
@Bean  
TestSetupModule testSetupModule() {  
    return new TestSetupModule()  
        .addEqualsForType(MyComplexType.class, (a, b) -> a.getId().equals(b.getId()));  
}  

```

### Static Stub Not Working

**Cause:** Class cannot be overridden (final, system class).  
**Solution:**

* Ensure the class is not `final`
* For system classes, additional ByteBuddy configuration may be required

Recommendations
---------------

1. **Use `name` for explicit identification** --- especially when stubbing multiple beans of the same type.
2. **Use spy for selective execution of real methods** --- for example, to throw exceptions under certain conditions.
3. **Enable `cloneArgsAndResult` for mutable objects** --- prevents unexpected data changes between test and stub.
4. **Move common stubs to container level** --- frequently used stubs (IdGenerator, random values) can be defined in a
   parent `Container` for reuse.
5. **Don't use `<stubCall>` for time** --- use `@MockJavaTime` and `NowSetter` for time management.
6. **Check `name` uniqueness** --- duplicate names lead to `IllegalArgumentException`.
7. **Use `disabled="true"` in `<stubCall>`** for temporarily disabling call verification without removing from XML.
8. **Register custom comparison in `TestSetupModule`** --- use `addEqualsForType()` for complex argument types.
9. **Use `stubClassName` for inaccessible classes** --- private, internal classes, classes without direct access.
