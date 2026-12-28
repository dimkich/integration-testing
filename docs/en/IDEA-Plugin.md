IntelliJ IDEA Integration (Plugin Support)
==========================================

[Russian version](../ru/IDEA-Plugin.md)

The **[Integration Testing](https://plugins.jetbrains.com/plugin/27576-integration-testing)** plugin transforms IntelliJ
IDEA into an interactive environment for test development and recording. It automatically injects JVM arguments
(`-D...`) into all **JUnit** and **TestNG** run configurations, allowing you to manage test behavior visually without
editing project configuration files.

## 1. Tool Window

Once installed, the **Integration Testing** tab appears in the IDEA tool window bar. All settings selected here are
applied "on the fly" to the next execution of any integration test in the project.

### Assertion Modes

Defines how test results are verified:

* **String**: Standard string comparison of expected and actual responses displayed in the JUnit console.
* **SaveActualData**: Recording mode. Assertions are skipped; at the end of the run the actual data is written into
  the test XML file.
* **File**: Interactive Diff mode. If results do not match, IDEA opens the **Standard Visual Diff Tool**. You can
  visually transfer data from Actual to Expected.
* **SingleFile**: The whole run is compared in a single diff window: the test file against the actual state.

### Repeat Modes

* **Once**: Standard single run.
* **UntilStopped**: Infinite execution loop. This is the primary mode for **Live Coding** new tests.

**Memory in UntilStopped mode.** On JUnit Platform 6.1+ (for example, Spring Boot 4.2), the framework automatically
enables JUnit's built-in `TestPlan` cleanup (`junit.platform.execution.memory.cleanup.enabled=true`) on startup, so
finished dynamic tests are not retained in memory. Cleanup can be disabled with the system property
`-Djunit.platform.execution.memory.cleanup.enabled=false`. Older JUnit versions (5.x and 6.0) do not provide this
cleanup, and `TestPlan` retains finished dynamic tests until the end of the run.

## 2. Live Test Development

The UntilStopped mode combined with **Debug** execution allows you to write tests on the fly without restarting the
Spring context.

### Technical Mechanism

In UntilStopped mode, the internal `InfiniteTestIterator` calls `init()` when the tests of the current run are
exhausted, and it **physically re-reads the XML file from the disk**.

### Development Workflow

* **Breakpoint**: Set a breakpoint in `DynamicTestBuilder.java` inside the `InfiniteTestIterator.init()` method on the
  line:

```java
  Test test = testMapper.readAllTests();
```

* **Run**: Start the test in **Debug** mode with `repeat = UntilStopped` and `assertion = File`.
* **Iteration**:
  * When the debugger hits the breakpoint, add a new `<test type="Case">` block to your XML (only the name and the
    request are required: `<bean>`, `<method>`, `<arg>`).
  * Press **Resume (F9)**.
  * The framework reads the updated file and executes the new test immediately.
  * If the result in the opened Diff window is correct, move it to "Expected" and click the **Save file assertion**
    button in the plugin.
  * Repeat the process for the next test case without stopping the debug session.

## 3. Stub Management (Mockito)

The plugin dynamically changes the behavior of objects declared with `@StubBean`, `@StubConstruction`, and
`@StubStaticMethods`:

* **alwaysCallRealMethods**: Stubs always call real methods, and call results are written into the test. Used to
  automatically harvest baseline data from a working system (for a spy, recording happens only together with
  `spyCreateData`).
* **callRealMethodsOnNoData**: If no matching `<stubCall>` is found in the XML, the real method is executed; if data
  exists, the value from the stub is returned.
* **returnMockOnNoData**: If no `<stubCall>` is found, a deep mock of the return type is returned (nothing for
  `void`). The returned mock is written into the test. Calling the real method takes priority: with
  `callRealMethodsOnNoData` or `alwaysCallRealMethods` enabled, the real method result is returned.
* **spyCreateData**: Real call results of spy objects are written into the test, as for regular stubs.

## 4. Database Debugging (Hibernate)

Enables detailed SQL logs without modifying `application.properties`:

* **hibernateShowSql**: Prints SQL queries to the console.
* **hibernateFormatSql**: Formats SQL queries in the console.
* **hibernateUseSqlComments**: Adds SQL comments to queries.
* **hibernateShowBindParams**: Sets loggers to TRACE level (`org.hibernate.type.descriptor.sql.BasicBinder` and
  `org.hibernate.orm.jdbc.bind` for Hibernate 5 and 6): you see the actual parameter values instead of `?`.

## 5. "Save file assertion" Button

This button performs a physical overwrite of the source XML test files in your `src/test/resources` folder.

The button is used with the `File` assertion mode: on a mismatch, the framework puts temporary comparison files into
`java.io.tmpdir/java_tests/`.

**How it works:**
The plugin takes the changes you manually transferred in the IDEA Diff window, matches them against the original file on
disk (using helper files `settings.txt` and `template.xml`), and patches the source code while preserving the original
XML structure and indentation. Writing goes through an IDEA command, so **Undo/Redo** and **Local History** work.
