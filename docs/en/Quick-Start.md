Quick Start
===========

Step 1: Add the Dependency
--------------------------

```
xml  
<!-- pom.xml -->  
<dependency>  
    <groupId>io.github.dimkich.integration.testing</groupId>  
    <artifactId>integration-testing</artifactId>  
    <version>0.4.0</version>  
    <scope>test</scope>  
</dependency>  

```

Step 2: Create a Testable Service
---------------------------------

```
java  
package com.example.service;  

import org.springframework.stereotype.Service;  

@Service  
public class GreetingService {  
    
    public String greet(String name) {  
        return "Hello, " + name + "!";  
    }  
    
    public Integer add(Integer a, Integer b) {  
        return a + b;  
    }  
}  

```

Step 3: Create a Test File
--------------------------

Create a file at `src/test/resources/tests/greeting.xml`:

```
xml  
<?xml version='1.0' encoding='UTF-8'?>  
<!-- @formatter:off -->  
<test type="Container">  
    <test type="Case" name="greeting">  
        <bean>greetingService</bean>  
        <method>greet</method>  
        <arg>World</arg>  
        <result>Hello, World!</result>  
    </test>  
    <test type="Case" name="addition">  
        <bean>greetingService</bean>  
        <method>add</method>  
        <arg type="Integer">10</arg>  
        <arg type="Integer">20</arg>  
        <result type="Integer">30</result>  
    </test>  
</test>  

```

> ⚠️ **Important:**
>
> * `type="String"` is **not specified** --- String is the default type
> * If `<result>` contains plain text without `type`, it is always treated as `String`
* `type` is only added for non-String types: `Integer`, `Boolean`, `BigDecimal`, etc.

Step 4: Create a Test Class
---------------------------

```
java  
package com.example;  

import io.github.dimkich.integration.testing.*;  
import org.junit.jupiter.api.DynamicNode;  
import org.junit.jupiter.api.TestFactory;  
import org.springframework.beans.factory.annotation.Autowired;  
import org.springframework.boot.test.context.SpringBootTest;  

import java.util.stream.Stream;  

@IntegrationTesting  
@SpringBootTest  
public class GreetingIntegrationTest {  
    
    private final DynamicTestBuilder dynamicTestBuilder;  
    
    @Autowired  
    public GreetingIntegrationTest(DynamicTestBuilder dynamicTestBuilder) {  
        this.dynamicTestBuilder = dynamicTestBuilder;  
    }  
    
    @TestFactory  
    Stream<DynamicNode> tests() throws Exception {  
        return dynamicTestBuilder.build("tests/greeting.xml");  
    }  
}  

```

💡 **Note:** The `@IntegrationTesting` annotation automatically imports `IntegrationTestConfig`, so you don't need to specify it in `@SpringBootTest(classes = ...)`.

Step 5: Run the Test
--------------------

```
bash  
mvn test -Dtest=GreetingIntegrationTest  

```

What Happens
------------

| Step | Description                                                                     |
|------|---------------------------------------------------------------------------------|
| 1    | `@IntegrationTesting` activates the framework and loads `IntegrationTestConfig` |
| 2    | `DynamicTestBuilder` reads `greeting.xml`                                       |
| 3    | Parses XML into `Container` → `Case` hierarchy                                  |
| 4    | Finds Spring bean `greetingService`                                             |
| 5    | Calls method `greet("World")`                                                   |
| 6    | Compares result with `<result>`                                                 |
| 7    | Reports success or failure in JUnit                                             |

Test Structure
--------------

```
test type="Container" (root, required)  
├── test type="Container" (nested container, optional)  
│   └── test type="Case" (test case)  
│       └── test type="Part" (test part, optional)  
└── test type="Case" (test case)  
    ├── bean: Spring bean name  
    ├── method: method name  
    ├── args: method arguments (repeated <arg>)  
    └── result: expected result (String by default)  

```

Example with Nesting
--------------------

```
xml  
<?xml version='1.0' encoding='UTF-8'?>  
<!-- @formatter:off -->  
<test type="Container">  
    <test type="Container" name="group1">  
        <test type="Case" name="scenario1">  
            <bean>greetingService</bean>  
            <method>greet</method>  
            <arg>Test</arg>  
            <result>Hello, Test!</result>  
        </test>  
        <test type="Case" name="scenario2">  
            <test type="Part" name="step1">  
                <bean>greetingService</bean>  
                <method>add</method>  
                <arg type="Integer">5</arg>  
                <arg type="Integer">5</arg>  
                <result type="Integer">10</result>  
            </test>  
            <test type="Part" name="step2">  
                <bean>greetingService</bean>  
                <method>add</method>  
                <arg type="Integer">10</arg>  
                <arg type="Integer">10</arg>  
                <result type="Integer">20</result>  
            </test>  
        </test>  
    </test>  
    
    <!-- Disabled test -->  
    <test type="Case" name="disabled" disabled="true">  
        <bean>greetingService</bean>  
        <method>greet</method>  
        <arg>Skip</arg>  
    </test>  
</test>  

```

Data Types for Args and Result
------------------------------

|  Java Type   |                XML Format                 |      `type` Attribute      |
|--------------|-------------------------------------------|----------------------------|
| `String`     | `<arg>text</arg>`                         | **not required** (default) |
| `Integer`    | `<arg type="Integer">1</arg>`             | required                   |
| `Long`       | `<arg type="Long">1</arg>`                | required                   |
| `Boolean`    | `<arg type="Boolean">true</arg>`          | required                   |
| `BigDecimal` | `<arg type="BigDecimal">1.23</arg>`       | required                   |
| `InetAddress` | `<arg type="InetAddress">localhost/127.0.0.1</arg>` | required (hostname preserved) |
| `null`       | `<arg xmlns:xsi="..." xsi:nil="true"/>`   | not required               |

💡 **Rule:** If `type` is not specified, the framework treats the value as `String`.

Handling Varargs in Arguments
-----------------------------

If the Spring bean method you are calling uses variable arguments (varargs), for example
`public Long rPush(String key, String... values)`, the variable part is passed as a single array
argument. The array type must match the declared element type: `String[]` for `String...`,
`Object[]` for generic `K...`/`V...` (erased to `Object[]`). A list (`ArrayList`) causes
`Method '...' not found on bean '...'`: the method is matched by the exact array type.

**Correct Example:**
```
    <test type="Part" name="Setup">
        <bean>redisStringFacade</bean>
        <method>rPush</method>
        <arg>list:key</arg>
        <arg type="String[]">
            <item>v1</item>
            <item>v2</item>
            <item>v3</item>
        </arg>
    </test>
```

Hooks (Optional)
----------------

Add to configuration for logging before/after test:

```
java  
@Configuration  
static class Config {  
    
    @Bean  
    BeforeTest beforeTest() {  
        return test -> System.out.println("Before: " + test.getName());  
    }  
    
    @Bean  
    AfterTest afterTest() {  
        return test -> System.out.println("After: " + test.getName());  
    }  
}  

```

Common Problems
---------------

### Test Fails with Comparison Error

**Cause:** Result does not match expected value.  
**Solution:**

* Fix `<result>` in the XML test file
* Check data types in `<arg>` (specify `type="..."` for non-String types)

### Test is Skipped Without Errors

**Cause:** Attribute `disabled="true"` on test or parent.  
**Solution:** Remove `disabled` or check inheritance of disabled state.

### `Method '...' not found on bean '...'`

**Cause:** Method not found by name and signature.  
**Solution:**

* Check method name in `<method>`
* Ensure types in `<arg>` match method parameters
* For non-String types, always specify `type="..."`

### Error Running Tests

**Cause:** Missing `@SpringBootTest` annotation on test class.  
**Solution:** Add `@SpringBootTest` to the test class (`@IntegrationTesting` does not replace `@SpringBootTest`).