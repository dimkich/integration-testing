TestSetupModule
===============

Overview
--------

`TestSetupModule` is the central configuration module of the framework for registering types, aliases, custom
serializers, and other serialization/deserialization settings for tests.

Purpose
-------

The module solves the following tasks:

| Task                           | Description                                                     |
|--------------------------------|-----------------------------------------------------------------|
| **Register polymorphic types** | Maps Java classes to logical names in test data                 |
| **Configure aliases**          | Sets an additional name for reading and writing a type in tests |
| **Customize Jackson**          | Add modules, filters, mixins for serialization                  |
| **Configure cloning**          | Configure cloning behavior for specific types                   |
| **Custom comparison**          | Register custom equality predicates for types                   |

Creating a Module
-----------------

```java
@Bean  
TestSetupModule testSetupModule() {  
    return new TestSetupModule()  
        .addSubTypes(MyDto.class, "MyDto")  
        .addAlias(ByteArrayResource.class, "Resource")  
        .addJacksonModule(new MyCustomModule());  
}  

```

You can declare several `TestSetupModule` beans --- their settings are merged.

Configuration Methods
---------------------

### Type Registration

| Method                                                                                | Description                                                           | Example                                                          |
|---------------------------------------------------------------------------------------|-----------------------------------------------------------------------|------------------------------------------------------------------|
| `addParentType(Class<?> type)`                                                        | Declares a base type: its registered subtypes are available in `type` | `.addParentType(AbstractMessage.class)`                          |
| `addBaseType(Class<?> baseType)`                                                      | The whole hierarchy is written under the base type name (simple name) | `.addBaseType(ParameterizedTypeReference.class)`                 |
| `addBaseType(Class<?> baseType, String name)`                                         | Same with an explicit name                                            | `.addBaseType(MyValue.class, "Value")`                           |
| `addSubTypes(Class<?> subType, String name)`                                          | Registers a subtype with an explicit name                             | `.addSubTypes(MyDto.class, "MyDto")`                             |
| `addSubTypes(Class<?>... classes)`                                                    | Registers subtypes with default names (simple name)                   | `.addSubTypes(MyDto1.class, MyDto2.class)`                       |
| `addSubTypes(String packageName)`                                                     | Scans a package and registers all classes as subtypes                 | `.addSubTypes("com.example.dto")`                                |
| `addSubTypes(String packageName, Set<Class<?>> exclude)`                              | Scans a package with exclusions                                       | `.addSubTypes("com.example.dto", Set.of(Excluded.class))`        |
| `addSubTypes(String packageName, Set<Class<?>> exclude, boolean includeInnerClasses)` | Same with inner classes included                                      | `.addSubTypes("com.example.dto", Set.of(), true)`                |
| `addSubTypes(JsonSubTypes jsonSubTypes)`                                              | Registers subtypes from `@JsonSubTypes` annotation                    | `.addSubTypes(Selector.class.getAnnotation(JsonSubTypes.class))` |

Package scanning walks subpackages and registers concrete classes: interfaces, abstract classes (except those with
a `@Lookup` method) and inner classes (unless explicitly included) are skipped. `addParentType` is needed for the
`type` attribute to work for a base type's subtypes; register the subtypes themselves via `addSubTypes`.
`addBaseType` assigns one shared name to a whole hierarchy: for example, any `ParameterizedTypeReference`
implementation is written in a test as `ParameterizedTypeReference`.

### Type Aliases

| Method                                     | Description                         | Example                                          |
|--------------------------------------------|-------------------------------------|--------------------------------------------------|
| `addAlias(Class<?> subType, String alias)` | Adds an alternative name for a type | `.addAlias(ByteArrayResource.class, "Resource")` |

An alias is an additional name for writing and reading the type in a test: an implementation
(`ImmutableCollections$List12`) or an unusual class (`ByteArrayResource`) is written under a familiar name
(`ArrayList`, `Resource`).

### Jackson Modules and Filters

| Method                                                            | Description                   | Example                                   |
|-------------------------------------------------------------------|-------------------------------|-------------------------------------------|
| `addJacksonModule(com.fasterxml.jackson.databind.Module module)`  | Adds a Jackson module         | `.addJacksonModule(new JavaTimeModule())` |
| `addJacksonFilter(String id, PropertyFilter filter)`              | Adds a Jackson filter         | `.addJacksonFilter("filterId", myFilter)` |

### Exception Message Normalization

| Method                                                                 | Description                                      | Example                                                                 |
|------------------------------------------------------------------------|--------------------------------------------------|-------------------------------------------------------------------------|
| `addExceptionMessageNormalizer(ExceptionMessageNormalizer normalizer)` | Adds a rule that normalizes an exception message | `.addExceptionMessageNormalizer(ExceptionMessageNormalizers.jackson())` |

Normalizers are applied only when serializing `Throwable` and `ExceptionDto`: the message in expected data
becomes stable across library versions, while the runtime object stays unchanged. Rules run in registration
order and each receives the result of the previous one. Ready rules live in `ExceptionMessageNormalizers`:
`jackson()`, `springHttp()`, `redissonChannel()`, `zookeeper()`. There are no rules by default.

### Cloning Configuration

| Method                                                              | Description                           | Example                                                                     |
|---------------------------------------------------------------------|---------------------------------------|-----------------------------------------------------------------------------|
| `clonerFieldAction(Class<?> type, String field, CopyAction action)` | Action for a specific field           | `.clonerFieldAction(Throwable.class, "stackTrace", CopyAction.ORIGINAL)`    |
| `clonerFieldAction(Field field, CopyAction action)`                 | Action for a field via reflection     | `.clonerFieldAction(field, CopyAction.ORIGINAL)`                            |
| `clonerTypeAction(Class<?> type, CopyAction action)`                | Action for all fields of a type       | `.clonerTypeAction(SecureRandom.class, CopyAction.ORIGINAL)`                |
| `clonerTypeAction(Predicate<Class<?>> type, CopyAction action)`     | Action for types matching a predicate | `.clonerTypeAction(Throwable.class::isAssignableFrom, CopyAction.ORIGINAL)` |

### Custom Comparison

| Method                                                                      | Description                                | Example                                                     |
|-----------------------------------------------------------------------------|--------------------------------------------|-------------------------------------------------------------|
| `addEqualsForType(Class<T> type, BiPredicate<? super T, ? super T> equals)` | Registers an equality predicate for a type | `.addEqualsForType(SecureRandom.class, (sr1, sr2) -> true)` |

The predicate is looked up by exact type, then by superclass and interface. A user predicate replaces the
framework preset and removes a change of this type from `<diff>`.

### Representation in `<diff>`

The methods below define how your types look in `<diff>`:

| Method                                                                    | What it defines                                                                                              |
|---------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------|
| `addDiffKeyPresenter(Class<T> type, DiffPresenter<? super T> presenter)`  | representation of a record key: a scalar body as text, a structured body as an object                        |
| `addDiffPresenter(Class<T> type, DiffPresenter<? super T> presenter)`     | representation of a value: body, type and attributes (the framework builds the diff itself)                  |
| `addDiffRenderer(Class<T> type, DiffRenderer<? extends T> renderer)`      | renderer of the body: how the difference of the body is calculated and written                               |
| `addEqualsForType(Class<T> type, BiPredicate<? super T, ? super T>)`      | equality predicate: a change of this type is not a diff                                                      |

The most specific registered type wins: a registration for a subtype replaces the one for its parent regardless
of registration order. A user registration of the same type replaces the built-in one. Key and value presenters
are looked up separately.

Contracts, examples and rules are in [Diff Extensibility](Storage-Diff-Extensibility.md). How to
read and write `<diff>` is described in [Storage Changes](Storage-Diff.md).

Configuration Examples
----------------------

```java
@Configuration  
public class AdvancedTestConfig {  
    
    @Bean  
    TestSetupModule testSetupModule() {  
        return new TestSetupModule()  
            // AbstractMessage type tree: subtypes are available via type in XML  
            .addParentType(AbstractMessage.class)  
            
            // Package scanning and registration from an annotation  
            .addSubTypes("com.example.dto", Set.of(DtoExcluded.class))  
            .addSubTypes(Selector.class.getAnnotation(JsonSubTypes.class))  
            
            // Aliases  
            .addAlias(ByteArrayResource.class, "Resource")  
            
            // Modules and mixins for Jackson  
            .addJacksonModule(new JavaTimeModule())  
            .addJacksonModule(new SimpleModule()  
                .setMixInAnnotation(Throwable.class, ThrowableMixIn.class)  
                .setMixInAnnotation(SecureRandom.class, SecureRandomMixIn.class))  
            
            // Stabilizing exception messages  
            .addExceptionMessageNormalizer(ExceptionMessageNormalizers.jackson())  
            
            // Cloning configuration  
            .clonerTypeAction(Throwable.class::isAssignableFrom, CopyAction.ORIGINAL)  
            .clonerTypeAction(SecureRandom.class, CopyAction.ORIGINAL)  
            
            // Custom comparison  
            .addEqualsForType(SecureRandom.class, (sr1, sr2) -> true);  
    }  
}  

```

Pre-registered Types
--------------------

The framework already registers the following common types:

### Test Types

| Class           | Name        |
|-----------------|-------------|
| `TestContainer` | `Container` |
| `TestCase`      | `Case`      |
| `TestPart`      | `Part`      |

### Primitives and Wrappers

| Class                                                                                   | Name        |
|-----------------------------------------------------------------------------------------|-------------|
| `String`, `Character`, `Long`, `Integer`, `Short`, `Byte`, `Double`, `Float`, `Boolean` | Simple name |
| `BigDecimal`, `BigInteger`                                                              | Simple name |
| `boolean`, `char`, `byte`, `short`, `int`, `long`, `double`, `float`                    | Simple name |

### Collections and Arrays

| Class                                                                                             | Name                  |
|---------------------------------------------------------------------------------------------------|-----------------------|
| `ArrayList`, `LinkedHashMap`, `TreeMap`, `LinkedHashSet`, `TreeSet`                               | Simple name           |
| `byte[]`, `short[]`, `int[]`, `long[]`, `double[]`, `boolean[]`, `char[]`, `Object[]`, `String[]` | Simple name with `[]` |

Immutable JDK lists (`List.of(...)`, `Collections.singletonList(...)`) are written via the `ArrayList` alias,
an immutable map via `LinkedHashMap`, and `ZoneOffset` via `ZoneId`.

### Date and Time

| Class                                                     | Name        |
|-----------------------------------------------------------|-------------|
| `LocalTime`, `OffsetTime`, `LocalDate`, `LocalDateTime`   | Simple name |
| `ZonedDateTime`, `Instant`, `Date`, `ZoneId`, `Duration`  | Simple name |

### Special Types

| Class                                                                                                                                                                                        | Name/Alias         |
|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------|
| `SecureRandom`, `CallRealMethod`, `InetAddress`                                                                                                                                              | Simple name        |
| `ByteArrayResource`                                                                                                                                                                          | `Resource` (alias) |
| `ByteArrayInputStream`                                                                                                                                                                       | Simple name        |
| `UUID`, `Class`, `DiffResult`                                                                                                                                                                | Simple name        |
| `Throwable`, `RuntimeException`, `IllegalStateException`, `NullPointerException`, `IllegalArgumentException`, `NumberFormatException`, `ClassCastException`, `UnsupportedOperationException` | Simple name        |

The framework registers the polymorphic base types (`Object`, `Throwable`, `Test`, `Type`, `AbstractMessage`,
`TestInit`) and base types (`Type`, `ParameterizedTypeReference`, `InetAddress`) itself. Other exception subtypes
(`IOException`, `AssertionError`, etc.) must be registered via `addSubTypes`.

💡 **Tip:** You don't need to register these types again --- they are already available for use in tests.

How It Works
------------

A type that appears in the `type` attribute must be registered. The test file uses the **logical name**
from the registration; a fully qualified class name in the `type` attribute is not supported. (In string type
descriptions --- the `type="Type"` attribute, `ParameterizedTypeReference`, serde `targetClass` --- a fully
qualified class name is allowed.) If a type is not registered, deserialization fails. Registering two types
under the same name is an error at startup: `SubType with name <name> already added`; registering a base type
twice gives `Base type with <class> already added`.

CopyAction for Cloning
----------------------

| Value                  | Description                                                    |
|------------------------|----------------------------------------------------------------|
| `CopyAction.DEFAULT`   | Default: copy the object if the type is not immutable          |
| `CopyAction.ORIGINAL`  | Use the original object (do not copy)                          |
| `CopyAction.NULL`      | Write `null` instead of the object (not for primitive fields)  |
| `CopyAction.SKIP`      | Skip the field (applicable to fields only)                     |

Common Problems
---------------

### Type Name Conflict

**Cause:** Two types are registered with the same logical name.  
**Solution:**

```java
// ❌ Error: SubType with name Dto already added  
.addSubTypes(FirstDto.class, "Dto")  
.addSubTypes(SecondDto.class, "Dto")  

// ✅ Correct  
.addSubTypes(FirstDto.class, "FirstDto")  
.addSubTypes(SecondDto.class, "SecondDto")  

```

### Type Not Found During Deserialization

**Cause:** The type is not registered in `TestSetupModule` and a short name is used in the `type` attribute.  
**Solution:** Register the type:

```java
.addSubTypes(MyMissingType.class, "MyMissingType")  
```

⚠️ **Important:** In the `type` attribute the framework uses only logical names from the registration; a fully
qualified name in `type` is not supported.

### A Type Is Unexpectedly Cloned or Not Copied

**Cause:** The wrong cloning action applies to the type or its field.  
**Solution:**

```java
// Do not copy the object (use the original)  
.clonerTypeAction(MyType.class, CopyAction.ORIGINAL)  

// Do not copy the whole hierarchy  
.clonerTypeAction(MyBaseType.class::isAssignableFrom, CopyAction.ORIGINAL)  

// Skip a specific field or use null  
.clonerFieldAction(MyType.class, "cache", CopyAction.SKIP)  

```

Recommendations
---------------

1. **Register polymorphic base types and subtypes** --- if a type appears in the `type` attribute (in `<arg>`,
   `<result>`, `<diff>`, etc.), declare the base type via `addParentType` and the subtypes via `addSubTypes`.
2. **Check name uniqueness** --- the framework will throw an exception if a type name is duplicated.
3. **Use package scanning for DTOs** --- instead of manually registering each type:

   ```java
   .addSubTypes("com.example.dto")  

   ```

4. **Configure cloning for mutable types that should not be copied** --- the built-in `Throwable`, `Resource`,
   `Type` are already configured; for your own shared objects set `CopyAction.ORIGINAL`.
5. **Remember:** Type names must be unique across all registered modules.  
