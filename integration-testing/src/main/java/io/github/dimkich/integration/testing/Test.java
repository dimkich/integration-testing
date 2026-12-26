package io.github.dimkich.integration.testing;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import eu.ciechanowiec.sneakyfun.SneakyConsumer;
import io.github.dimkich.integration.testing.execution.BeanMethodCall;
import io.github.dimkich.integration.testing.execution.BeanMethodInvoker;
import io.github.dimkich.integration.testing.execution.StubCall;
import io.github.dimkich.integration.testing.execution.TestHook;
import io.github.dimkich.integration.testing.initialization.TestInit;
import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.storage.diff.model.StorageDiff;
import io.github.dimkich.integration.testing.initialization.Failure;
import io.github.dimkich.integration.testing.web.stub.WebStubCall;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldNameConstants;

import java.lang.reflect.InvocationTargetException;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Abstract base class representing a test in the integration testing framework.
 * <p>
 * This class supports a hierarchical test structure with three structural test types:
 * <ul>
 *   <li><b>{@link TestContainer}</b> - A container that groups test cases or other containers. Can be the root or a child of another TestContainer</li>
 *   <li><b>{@link TestCase}</b> - A test case that must be a child of a TestContainer</li>
 *   <li><b>{@link TestPart}</b> - A test part that must be a child of a TestCase</li>
 * </ul>
 * The {@link Scope} enum additionally provides {@link Scope#TestLeaf} as a selector for every
 * executable leaf (a standalone test case or a test part).
 * Each test can:
 * <ul>
 *   <li>Execute methods on Spring beans using reflection</li>
 *   <li>Handle inbound and outbound messages</li>
 *   <li>Define stub calls for verification</li>
 *   <li>Store custom data for test-specific needs</li>
 *   <li>Track data storage differences</li>
 *   <li>Be disabled individually or inherit disabled state from parent</li>
 * </ul>
 * <p>
 * Tests support initialization through {@link TestInit} configurations and maintain
 * parent-child relationships for proper lifecycle management (before/after hooks).
 * <p>
 * This class is designed to be serialized/deserialized from XML/JSON test configurations
 * using Jackson annotations.
 *
 * @author dimkich
 * @see TestInit
 * @see TestHook
 * @see StubCall
 * @see WebStubCall
 * @see AbstractMessage
 * @see TestContainer
 * @see TestCase
 * @see TestPart
 */
@Getter
@Setter
@FieldNameConstants
@JsonIgnoreProperties("type")
@JsonRootName(value = "test")
@JsonPropertyOrder({"name", "init", "before", "bean", "method", "args", "inboundMessage", "stubCall", "webStubCall",
        "result", "custom", "diff", "outboundMessages", "after", "test"})
public abstract class Test extends BeanMethodCall {
    /**
     * Enumeration of test scopes in the hierarchical test structure.
     * <p>
     * The structural hierarchy must follow: {@link TestContainer} → ({@link TestContainer} | {@link TestCase}) → {@link TestCase} → {@link TestPart}.
     * {@link #TestLeaf} is a scope selector for every executable leaf (a standalone {@link TestCase} or a {@link TestPart});
     * a test node itself never returns it.
     */
    public enum Scope {
        /**
         * Container that groups test cases or other containers. Can be the root or a child of another {@link TestContainer}
         */
        TestContainer,
        /**
         * Test case that must be a child of a {@link TestContainer}
         */
        TestCase,
        /**
         * Test part that must be a child of a {@link TestCase}
         */
        TestPart,
        /**
         * Every executable leaf: a standalone test case or a test part
         */
        TestLeaf
    }

    @JacksonXmlProperty(isAttribute = true)
    private String name;
    @JacksonXmlProperty(isAttribute = true)
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private boolean disabled;
    @JsonProperty("init")
    @JsonManagedReference
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<TestInit> inits = new ArrayList<>();
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<TestHook> before = new ArrayList<>();
    private AbstractMessage inboundMessage;
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<StubCall> stubCall = new ArrayList<>();
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<WebStubCall> webStubCall = new ArrayList<>();
    private Object result;
    @Getter(value = AccessLevel.PACKAGE, onMethod_ = @JsonProperty)
    @Setter(value = AccessLevel.PACKAGE, onMethod_ = @JsonProperty)
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private Map<String, Object> custom;
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<StorageDiff> diff;
    @JsonProperty("outboundMessage")
    private List<AbstractMessage> outboundMessages;
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<TestHook> after = new ArrayList<>();
    @JsonBackReference
    private Test parentTest;
    @JsonManagedReference
    @JsonProperty("test")
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<Test> subTests = new ArrayList<>();
    @JsonIgnore
    private boolean initialized;
    @JsonIgnore
    private Boolean calculatedDisabled;
    @JsonIgnore
    private int lineNumber;
    @JsonIgnore
    private int columnNumber;

    /**
     * Sets storage differences in storage name order, so the order of blocks in a test file does
     * not affect the result.
     *
     * @param diff storage differences, may be {@code null}
     */
    public void setDiff(List<StorageDiff> diff) {
        this.diff = diff == null ? null
                : diff.stream().sorted(Comparator.comparing(StorageDiff::storage)).toList();
    }

    /**
     * Returns the scope of this test.
     *
     * @return the test scope ({@link TestContainer}, {@link TestCase}, or {@link TestPart} as a test node)
     */
    @JsonIgnore
    public abstract Scope getScope();

    /**
     * Returns the declaration of one-time before hooks owned by this test element.
     *
     * @return hooks without {@code applyTo}
     */
    @JsonIgnore
    public List<TestHook> getOwnBeforeHooks() {
        return before == null ? List.of() : before.stream().filter(TestHook::isOneTime).toList();
    }

    /**
     * Returns before hooks expanded to the given scope.
     *
     * @param scope target scope
     * @return hooks with {@code applyTo} equal to the scope
     */
    @JsonIgnore
    public List<TestHook> getScopedBeforeHooks(Scope scope) {
        return before == null ? List.of() : before.stream().filter(hook -> hook.appliesTo(scope)).toList();
    }

    /**
     * Returns the declaration of one-time after hooks owned by this test element.
     *
     * @return hooks without {@code applyTo}
     */
    @JsonIgnore
    public List<TestHook> getOwnAfterHooks() {
        return after == null ? List.of() : after.stream().filter(TestHook::isOneTime).toList();
    }

    /**
     * Returns after hooks expanded to the given scope.
     *
     * @param scope target scope
     * @return hooks with {@code applyTo} equal to the scope
     */
    @JsonIgnore
    public List<TestHook> getScopedAfterHooks(Scope scope) {
        return after == null ? List.of() : after.stream().filter(hook -> hook.appliesTo(scope)).toList();
    }

    /**
     * Whether this test element has a before hook without {@code applyTo}.
     *
     * @return {@code true} when there is a one-time before hook
     */
    @JsonIgnore
    public boolean hasOneTimeBefore() {
        return !getOwnBeforeHooks().isEmpty();
    }

    /**
     * Returns the scopes whose before hooks run on this executable leaf, in execution order.
     *
     * @param testCaseEntered whether entering this leaf also enters a new test case
     * @return active scopes in execution order
     */
    @JsonIgnore
    public List<Scope> getBeforeHookScopes(boolean testCaseEntered) {
        List<Scope> scopes = new ArrayList<>();
        if (testCaseEntered) {
            scopes.add(Scope.TestCase);
        }
        if (matchesScope(Scope.TestPart)) {
            scopes.add(Scope.TestPart);
        }
        scopes.add(Scope.TestLeaf);
        return scopes;
    }

    /**
     * Returns the scopes whose after hooks run when this test element is left, in reverse order.
     *
     * @return active scopes in execution order
     */
    @JsonIgnore
    public List<Scope> getAfterHookScopes() {
        List<Scope> scopes = new ArrayList<>();
        for (Scope scope : List.of(Scope.TestLeaf, Scope.TestPart, Scope.TestCase)) {
            if (matchesScope(scope)) {
                scopes.add(scope);
            }
        }
        return scopes;
    }

    /**
     * Executes the one-time before hooks declared on this test element.
     *
     * @param beanMethodInvoker invoker resolving beans and methods
     * @throws InvocationTargetException if a hook method throws an exception
     */
    public void invokeOwnBefore(BeanMethodInvoker beanMethodInvoker) throws InvocationTargetException {
        for (TestHook hook : getOwnBeforeHooks()) {
            hook.invoke(beanMethodInvoker, this);
        }
    }

    /**
     * Executes the before hooks of active ancestors matching the given scope.
     *
     * @param scope             active scope
     * @param beanMethodInvoker invoker resolving beans and methods
     * @throws InvocationTargetException if a hook method throws an exception
     */
    public void invokeScopedBefore(Scope scope, BeanMethodInvoker beanMethodInvoker) throws InvocationTargetException {
        for (TestHook hook : getScopedBeforeHooks(scope)) {
            hook.invoke(beanMethodInvoker, this);
        }
    }

    /**
     * Executes the one-time after hooks declared on this test element, collecting failures.
     *
     * @param beanMethodInvoker invoker resolving beans and methods
     * @param failures          shared failure collector
     */
    public void invokeOwnAfter(BeanMethodInvoker beanMethodInvoker, Failure failures) {
        for (TestHook hook : getOwnAfterHooks()) {
            failures.run(() -> hook.invoke(beanMethodInvoker, this));
        }
    }

    /**
     * Executes the after hooks matching the given scope, collecting failures.
     *
     * @param scope             active scope
     * @param beanMethodInvoker invoker resolving beans and methods
     * @param failures          shared failure collector
     */
    public void invokeScopedAfter(Scope scope, BeanMethodInvoker beanMethodInvoker, Failure failures) {
        for (TestHook hook : getScopedAfterHooks(scope)) {
            failures.run(() -> hook.invoke(beanMethodInvoker, this));
        }
    }

    /**
     * Checks whether this test element matches the given scope. {@link Scope#TestLeaf} matches
     * every executable leaf, including standalone cases and every part.
     *
     * @param scope scope to check
     * @return {@code true} when the test matches the scope
     */
    @JsonIgnore
    public boolean matchesScope(Scope scope) {
        return switch (scope) {
            case TestCase -> getScope() == Scope.TestCase;
            case TestPart -> getScope() == Scope.TestPart;
            case TestLeaf -> !isContainer();
            case TestContainer -> false;
        };
    }

    /**
     * Checks if this test is a container (has subtests).
     *
     * @return true if this test has subtests, false otherwise
     */
    @JsonIgnore
    public boolean isContainer() {
        return !subTests.isEmpty();
    }

    /**
     * Validates the test hierarchy structure.
     * <p>
     * Ensures that:
     * <ul>
     *   <li>The root test is of type {@link TestContainer}</li>
     *   <li>{@link TestContainer} can be a child of {@link TestContainer} (nested containers)</li>
     *   <li>{@link TestCase} can only be a child of {@link TestContainer}</li>
     *   <li>{@link TestPart} can only be a child of {@link TestCase}</li>
     * </ul>
     *
     * @throws RuntimeException if the hierarchy structure is invalid
     */
    @JsonIgnore
    public void check() {
        if (parentTest == null && getScope() != Scope.TestContainer) {
            throw new RuntimeException("Root <test> must be of type=\"Container\"");
        }
        if (getScope() == Scope.TestCase && parentTest.getScope() != Scope.TestContainer) {
            throw new RuntimeException("<test type=\"Case\"> can only be a child of <test type=\"Container\">");
        }
        if (getScope() == Scope.TestPart && parentTest.getScope() != Scope.TestCase) {
            throw new RuntimeException("<test type=\"Part\"> can only be a child of <test type=\"Case\">");
        }
    }

    /**
     * Executes the before hook for this test and its parent hierarchy.
     * <p>
     * If the test is already initialized, it will fix the after hooks for subtests.
     * Otherwise, it recursively calls before on the parent test, validates the test structure,
     * executes the before consumer, and marks the test as initialized. The test is marked
     * initialized even when the before consumer fails, so the after hook still cleans up
     * partial initialization.
     *
     * @param before the consumer to execute before the test runs
     * @param after the consumer to execute after the test runs (used for fixing subtests)
     * @throws Exception if an error occurs during execution
     */
    public void before(SneakyConsumer<Test, Exception> before, SneakyConsumer<Test, Exception> after) throws Exception {
        if (initialized) {
            fixAfter(after);
        } else {
            if (parentTest != null) {
                parentTest.before(before, after);
            }
            check();
            if (getScope() == Scope.TestCase) {
                resetStubs();
            }
            try {
                before.accept(this);
            } finally {
                initialized = true;
            }
        }
    }

    /**
     * Resets result and response counters of this test and all its parent tests, so every test
     * case starts from the first configured stub result while its parts share the sequence.
     */
    public void resetStubs() {
        stubCall.forEach(StubCall::reset);
        webStubCall.forEach(WebStubCall::reset);
        if (parentTest != null) {
            parentTest.resetStubs();
        }
    }

    private void fixAfter(SneakyConsumer<Test, Exception> after) {
        for (Test test : subTests) {
            if (test.initialized) {
                test.fixAfter(after);
                if (test.initialized) {
                    test.after(after, null);
                }
            }
        }
    }

    /**
     * Executes the after hook for this test and propagates to parent if needed.
     * <p>
     * If the test is initialized, executes the after consumer and marks it as uninitialized.
     * If this is the last leaf test or matches the lastTest parameter, propagates the after
     * hook to the parent test.
     *
     * @param after the consumer to execute after the test runs
     * @param lastTest the last test that was executed, used to determine if parent should be called
     */
    public void after(SneakyConsumer<Test, Exception> after, Test lastTest) {
        Throwable failure = null;
        if (initialized) {
            try {
                after.accept(this);
            } catch (Throwable t) {
                failure = t;
            } finally {
                initialized = false;
            }
        }
        if ((lastTest == this || isLastLeaf()) && parentTest != null) {
            try {
                parentTest.after(after, lastTest == this ? parentTest : lastTest);
            } catch (Throwable t) {
                failure = Failure.combine(failure, t);
            }
        }
        Failure.rethrow(failure);
    }

    /**
     * Gets the calculated disabled state of this test.
     * <p>
     * A test is disabled if it is explicitly disabled or if any of its parent tests are disabled.
     * The result is cached after the first calculation.
     *
     * @return true if this test or any parent is disabled, false otherwise
     */
    public Boolean getCalculatedDisabled() {
        if (calculatedDisabled == null) {
            calculatedDisabled = disabled || (parentTest != null && parentTest.getCalculatedDisabled());
        }
        return calculatedDisabled;
    }

    @JsonIgnore
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public boolean isFirstLeaf() {
        if (parentTest == null) {
            return true;
        }
        return parentTest.getSubTests().get(0) == this;
    }

    /**
     * Checks if this test is the last leaf in its parent's subtests list.
     * <p>
     * A root test (no parent) is considered the last leaf.
     *
     * @return true if this is the last child of its parent, or if it has no parent
     */
    @JsonIgnore
    public boolean isLastLeaf() {
        if (parentTest == null) {
            return true;
        }
        return parentTest.getSubTests().get(parentTest.getSubTests().size() - 1) == this;
    }

    /**
     * Adds a custom key-value pair to this test's custom data map.
     * <p>
     * The custom map is initialized as a TreeMap if it doesn't exist.
     *
     * @param key the key to store the value under
     * @param value the value to store
     */
    public void addCustom(String key, Object value) {
        if (custom == null) {
            custom = new TreeMap<>();
        }
        custom.put(key, value);
    }

    /**
     * Retrieves a custom value by key from this test's custom data map.
     *
     * @param key the key to look up
     * @return the value associated with the key, or null if the key doesn't exist or custom map is null
     */
    public Object getCustom(String key) {
        return custom == null ? null : custom.get(key);
    }

    /**
     * Clears all custom data from this test's custom data map.
     * <p>
     * Does nothing if the custom map is null.
     */
    public void clearCustom() {
        if (custom != null) {
            custom.clear();
        }
    }

    /**
     * Executes the bean method call described by this test.
     * <p>
     * The actual lookup and invocation are delegated to {@link BeanMethodInvoker}, so tests,
     * {@code <before>}/{@code <after>} hooks and {@code OnTableChangeInit} share the same invocation rules.
     * If the method throws an exception, the exception is passed to the result converter instead
     * of being propagated; the converter is applied to the method return value otherwise.
     *
     * @param invoker           invoker that resolves the bean and invokes the method
     * @param resultConverter   function that converts the method result or exception
     * @throws InvocationTargetException if the method throws an exception and the converter does not handle it
     * @throws IllegalStateException     if the test has no bean method call or the method cannot be invoked
     */
    @SuppressWarnings("RedundantThrows")
    public void executeMethod(BeanMethodInvoker invoker, BiFunction<String, Object, Object> resultConverter)
            throws InvocationTargetException {
        if (getBean() == null || getMethod() == null) {
            throw new IllegalStateException(String.format("Test %s has no bean method call", getFullName()));
        }
        try {
            result = resultConverter.apply(getMethod(), invoker.invoke(this));
        } catch (InvocationTargetException e) {
            result = resultConverter.apply(getMethod(), e.getTargetException());
        }
    }

    /**
     * Removes regular and web stub calls that were declared in this test but were not used during
     * execution.
     * <p>
     * Only leaf tests are cleaned: a {@link TestPart} or a {@link TestCase} without parts.
     * Container tests and cases with parts keep their stub calls because nested tests may use them.
     */
    public synchronized void removeUnusedStubCalls() {
        if (!isContainer()) {
            stubCall.removeIf(stubCall -> !stubCall.isUsed());
            webStubCall.removeIf(webStubCall -> !webStubCall.isUsed());
        }
    }

    /**
     * Adds a dynamically recorded stub call to this test.
     * <p>
     * Called from stub invocations, so the list is updated under synchronization and is safe
     * when the application under test invokes stubs from background threads.
     *
     * @param stubCall recorded stub call
     */
    public synchronized void addStubCall(StubCall stubCall) {
        this.stubCall.add(stubCall);
    }

    /**
     * Returns a stream of this test and all its parents in ascending order (root to this).
     * <p>
     * The stream starts with the root test and ends with this test.
     *
     * @return a stream containing this test and all its parents, from root to this
     */
    @JsonIgnore
    public Stream<Test> getParentsAndItselfAsc() {
        if (parentTest == null) {
            return Stream.of(this);
        }
        return Stream.concat(parentTest.getParentsAndItselfAsc(), Stream.of(this));
    }

    /**
     * Returns a stream of this test and all its parents in descending order (this to root).
     * <p>
     * The stream starts with this test and ends with the root test.
     *
     * @return a stream containing this test and all its parents, from this to root
     */
    @JsonIgnore
    public Stream<Test> getParentsAndItselfDesc() {
        if (parentTest == null) {
            return Stream.of(this);
        }
        return Stream.concat(Stream.of(this), parentTest.getParentsAndItselfDesc());
    }

    /**
     * Returns the full name of this test by concatenating all parent names and this test's name.
     * <p>
     * Names are quoted and joined with commas. Null names are filtered out.
     * Example: "Container", "Case", "Part"
     *
     * @return a comma-separated string of all test names in the hierarchy from root to this
     */
    @JsonIgnore
    public String getFullName() {
        return getParentsAndItselfAsc()
                .map(Test::getName)
                .filter(Objects::nonNull)
                .map(n -> '"' + n + '"')
                .collect(Collectors.joining(", "));
    }

    /**
     * Returns the depth level of this test in the hierarchy.
     * <p>
     * Root tests (no parent) are at level 0. Each level down increases the level by 1.
     *
     * @return the depth level (0 for root, 1 for first level children, etc.)
     */
    @JsonIgnore
    public int getLevel() {
        if (parentTest == null) {
            return 0;
        }
        return parentTest.getLevel() + 1;
    }

    /**
     * Filters this test based on the given predicate.
     * <p>
     * Returns an Optional containing this test if the predicate matches, empty otherwise.
     *
     * @param predicate the predicate to test this test against
     * @return Optional.of(this) if predicate matches, Optional.empty() otherwise
     * @throws NullPointerException if predicate is null
     */
    public Optional<Test> filter(Predicate<Test> predicate) {
        Objects.requireNonNull(predicate);
        return predicate.test(this) ? Optional.of(this) : Optional.empty();
    }

    /**
     * Filters this test based on its level in the hierarchy.
     *
     * @param level the level to match against
     * @return Optional.of(this) if this test's level matches, Optional.empty() otherwise
     */
    public Optional<Test> filterLevel(int level) {
        return getLevel() == level ? Optional.of(this) : Optional.empty();
    }
}
