package io.github.dimkich.integration.testing.execution;

import io.github.dimkich.integration.testing.*;
import io.github.dimkich.integration.testing.assertion.AssertionConfig;
import io.github.dimkich.integration.testing.comparison.ObjectComparisonService;
import io.github.dimkich.integration.testing.execution.junit.ExecutionListener;
import io.github.dimkich.integration.testing.format.CompositeTestMapper;
import io.github.dimkich.integration.testing.initialization.InitializationService;
import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.message.TestMessages;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import io.github.dimkich.integration.testing.util.Failure;
import io.github.dimkich.integration.testing.util.TestTimings;
import io.github.dimkich.integration.testing.wait.completion.WaitCompletionList;
import io.github.sugarcubes.cloner.Cloner;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Assumptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.util.FileSystemUtils;

import java.io.File;
import java.nio.file.Path;
import java.util.*;

/**
 * Executes integration tests with support for lifecycle management, message handling,
 * and test assertions.
 * <p>
 * This class orchestrates the complete test execution lifecycle:
 * <ul>
 *   <li><b>Before phase:</b> Initializes test environment, sets up test data storages,
 *       executes before-test hooks, and prepares test directories</li>
 *   <li><b>Execution phase:</b> Runs the test method or sends inbound messages,
 *       polls for outbound messages, tracks data storage changes, and performs assertions</li>
 *   <li><b>After phase:</b> Executes after-test hooks, performs cleanup, and handles
 *       test completion</li>
 * </ul>
 * <p>
 * The executor supports both method-based test execution and message-driven test execution.
 * It integrates with Spring's BeanFactory for dependency injection and uses various
 * extension points (BeforeTest, AfterTest, TestConverter) for customization.
 * <p>
 * Thread safety: This class is not thread-safe. Each test execution should use
 * a separate instance or ensure proper synchronization.
 *
 * @author dimkich
 */
@RequiredArgsConstructor
@Slf4j
@Setter
public class TestExecutor {
    /**
     * Flag to ensure the tests temporary directory is cleared only once per test run.
     */
    private static boolean testsTempDirCleared = false;
    /**
     * Invoker used to resolve beans and invoke their methods during test execution.
     */
    private final BeanMethodInvoker beanMethodInvoker;
    /**
     * Assertion service for comparing expected and actual test results.
     */
    private final Assertion assertion;
    /**
     * Manages waiting for asynchronous operations to complete during test execution.
     */
    private final WaitCompletionList waitCompletion;
    /**
     * List of before-test hooks to execute before each test.
     */
    private final List<BeforeTest> beforeTests;
    /**
     * List of test converters to transform test data during execution.
     */
    private final List<TestConverter> testConverters;
    /**
     * List of after-test hooks to execute after each test.
     */
    private final List<AfterTest> afterTests;
    /**
     * Mapper for formatting and mapping test information.
     */
    private final CompositeTestMapper testMapper;
    /**
     * Cloner for deep copying test results to avoid side effects.
     */
    private final Cloner cloner;
    /**
     * Message store for sending inbound messages and retrieving outbound messages
     * during test execution.
     */
    private final TestMessages testMessages;
    /**
     * Service for comparing stub arguments during stub call matching.
     */
    private final ObjectComparisonService objectComparisonService;
    /**
     * Active registry of regular stub calls indexed by stub name and method.
     */
    private final StubCallRegistry stubCallRegistry;
    /**
     * Executes declarative {@code <before>}/{@code <after>} hooks of test elements.
     */
    private final TestHookRunner testHookRunner;
    /**
     * Service for initializing and cleaning up test state before and after tests.
     */
    @Setter(onMethod_ = {@Autowired, @Lazy})
    private InitializationService initializationService;

    /**
     * When true, errors during inbound message sending are captured in the test response
     * instead of propagating. This enables testing error scenarios like adapter chain
     * failures. Intended for framework self-testing only.
     */
    @Setter(onMethod_ = @Value("${integration.testing.self-testing:false}"))
    private boolean selfTesting;
    /**
     * Manages test data storages and tracks differences between expected and actual states.
     */
    @Setter(onMethod_ = {@Autowired, @Lazy})
    private TestDataStorages testDataStorages;
    /**
     * Directory path where test temporary files are stored.
     * Only set for root-level tests when test temporary directory is enabled.
     */
    @Getter
    private Path testsDir;
    /**
     * The currently executing test instance.
     */
    @Getter
    private Test test;
    /**
     * Listener for test execution events, used to track test hierarchy and find previous tests.
     */
    @Setter
    private ExecutionListener executionListener;
    /**
     * The last executed test in the test hierarchy, used for context in after hooks.
     */
    @Getter
    @Setter
    private Test lastTest;
    /**
     * Expected outbound messages of the currently executed test, saved before the
     * {@link Test} instance is cleared. Used to align the captured messages to the
     * order defined in the test file.
     */
    private List<AbstractMessage> expectedOutboundMessages;

    /**
     * Prepares the test for execution by initializing the test state and executing
     * before-test hooks.
     * <p>
     * This method:
     * <ul>
     *   <li>Sets the current test instance</li>
     *   <li>Logs test information</li>
     *   <li>Skips disabled tests</li>
     *   <li>Resets test state (response, data storage diff, outbound messages)</li>
     *   <li>Executes test's before hooks and before-test extensions</li>
     *   <li>Waits for asynchronous work started during initialization, so data storage
     *       snapshots are taken from a synchronized state</li>
     *   <li>Prepares test data storages for the upcoming test</li>
     * </ul>
     * <p>
     * For root-level tests, this method also:
     * <ul>
     *   <li>Finds the last executed test</li>
     *   <li>Creates and clears the test temporary directory if enabled</li>
     * </ul>
     *
     * @param expectedTest the test to prepare for execution
     * @throws Exception if an error occurs during test preparation
     */
    public void before(Test expectedTest) throws Exception {
        long timingStart = TestTimings.start();
        expectedOutboundMessages = null;
        test = expectedTest;
        log.info(">>> {}", test.getFullName());
        log.info(testMapper.getCurrentPathAndLocation(test));
        if (test.getCalculatedDisabled()) {
            TestTimings.stop("case.before", timingStart);
            return;
        }
        expectedOutboundMessages = test.getOutboundMessages() == null
                ? null : new ArrayList<>(test.getOutboundMessages());
        assertion.setExpected(test);
        test.setResult(null);
        test.setDiff(null);
        test.setOutboundMessages(null);
        testMessages.reset();
        waitCompletion.start();
        long initStart = TestTimings.start();
        this.test.before(this::beforeConsumer, this::afterConsumer);
        TestTimings.stop("case.before.init", initStart);
        long waitStart = TestTimings.start();
        waitCompletion.waitCompletion("case.before.wait");
        TestTimings.stop("case.before.wait", waitStart);
        long storagesStart = TestTimings.start();
        testDataStorages.prepareForTest();
        TestTimings.stop("case.before.storages", storagesStart);
        TestTimings.stop("case.before", timingStart);
    }

    /**
     * Internal callback executed during the before phase of test execution.
     * <p>
     * Handles root-level test initialization including directory setup and
     * test data storage initialization. Also executes initialization service
     * and before-test hooks.
     *
     * @param t the test being prepared
     * @throws Exception if an error occurs during initialization
     */
    private void beforeConsumer(Test t) throws Exception {
        testHookRunner.enter(t);
        stubCallRegistry.add(t);
        if (t.getParentTest() == null) {
            lastTest = executionListener.findLastTest(t);
            testsDir = null;
            if (assertion.useTestTempDir()) {
                testsDir = Path.of(AssertionConfig.resultDir).resolve(executionListener.getTestFilePath());
                if (!testsTempDirCleared) {
                    File dir = new File(AssertionConfig.resultDir);
                    if (!dir.exists() && !dir.mkdirs()) {
                        throw new RuntimeException("Failed to create directory " + dir.getAbsolutePath());
                    }
                    for (File file : Objects.requireNonNull(dir.listFiles())) {
                        FileSystemUtils.deleteRecursively(file);
                    }
                    testsTempDirCleared = true;
                }
            }
        }
        t.clearCustom();
        long setupsStart = TestTimings.start();
        try {
            initializationService.beforeTest(t);
        } catch (Exception e) {
            testHookRunner.beforeFailed(t);
            throw e;
        } finally {
            TestTimings.stop("case.before.init.setups", setupsStart);
        }
        for (BeforeTest beforeTest : beforeTests) {
            if (TestTimings.isEnabled()) {
                long hookStart = TestTimings.start();
                try {
                    beforeTest.before(t);
                } finally {
                    TestTimings.stop("case.before.init.hook." + TestTimings.componentName(beforeTest), hookStart);
                }
            } else {
                beforeTest.before(t);
            }
        }
    }

    /**
     * Executes the test by either running the test method or sending an inbound message.
     * <p>
     * The execution flow:
     * <ol>
     *   <li>Starts the wait completion tracker for asynchronous operations</li>
     *   <li>If the test has an inbound message, sends it through the message store</li>
     *   <li>Otherwise, executes the test method using reflection on Spring beans</li>
     *   <li>Waits for all asynchronous operations to complete</li>
     *   <li>Polls for outbound messages if a message store is configured</li>
     *   <li>Captures data storage differences</li>
     *   <li>Applies all test converters to transform the test data</li>
     *   <li>Performs assertions comparing expected and actual test results</li>
     * </ol>
     * <p>
     *
     * @throws Exception if an error occurs during test execution or assertion
     */
    public void runTest() throws Exception {
        long timingStart = TestTimings.start();
        if (test.getCalculatedDisabled()) {
            TestTimings.stop("case.run", timingStart);
            return;
        }
        waitCompletion.start();
        StubAnswer.enable(() -> {
            long actionStart = TestTimings.start();
            try {
                AbstractMessage message = test.getInboundMessage();
                if (message != null) {
                    try {
                        testMessages.send(message);
                    } catch (Exception e) {
                        log.error("", e);
                        if (selfTesting) {
                            test.setResult(e);
                        } else {
                            throw e;
                        }
                    }
                } else {
                    test.executeMethod(beanMethodInvoker, (m, r) -> cloner.clone(r));
                }
            } finally {
                TestTimings.stop("case.run.action", actionStart);
                long waitStart = TestTimings.start();
                waitCompletion.waitCompletion("case.run.wait");
                TestTimings.stop("case.run.wait", waitStart);
            }
        });

        long messagesStart = TestTimings.start();
        List<AbstractMessage> messages = testMessages.pollMessages();
        test.setOutboundMessages(messages.isEmpty() ? null : messages);
        TestTimings.stop("case.run.messages", messagesStart);
        long diffStart = TestTimings.start();
        test.setDiff(testDataStorages.getDiff());
        TestTimings.stop("case.run.diff", diffStart);
        long convertersStart = TestTimings.start();
        testConverters.forEach(c -> c.convertNoException(test));
        TestTimings.stop("case.run.converters", convertersStart);
        long postStart = TestTimings.start();
        stubCallRegistry.removeUnused(test);
        test.removeUnusedStubCalls();
        if (test.getOutboundMessages() != null) {
            test.setOutboundMessages(alignActualToExpected(expectedOutboundMessages, test.getOutboundMessages()));
        }
        TestTimings.stop("case.run.post", postStart);

        long assertStart = TestTimings.start();
        assertion.assertTestsEquals(test);
        TestTimings.stop("case.run.assert", assertStart);
        TestTimings.stop("case.run", timingStart);
    }

    /**
     * Cleans up after test execution by executing after-test hooks and performing
     * final cleanup operations.
     * <p>
     * This method:
     * <ul>
     *   <li>Executes the test's after hooks and after-test extensions</li>
     *   <li>Aborts the test if it was disabled</li>
     *   <li>Clears the current test reference</li>
     * </ul>
     * <p>
     * The test reference is always cleared, even if an exception occurs during the hooks.
     */
    public void after() {
        long timingStart = TestTimings.start();
        Test finished = test;
        Test root = rootOf(finished);
        boolean rootWasInitialized = root.isInitialized();
        try {
            finished.after(this::afterConsumer, lastTest);
            if (finished.getCalculatedDisabled()) {
                Assumptions.abort();
            }
        } finally {
            TestTimings.stop("case.after", timingStart);
            this.test = null;
            expectedOutboundMessages = null;
            if (rootWasInitialized && !root.isInitialized()) {
                lastTest = null;
            }
        }
    }

    private static Test rootOf(Test test) {
        Test root = test;
        while (root.getParentTest() != null) {
            root = root.getParentTest();
        }
        return root;
    }

    /**
     * Internal callback executed during the after phase of test execution.
     * <p>
     * Executes the initialization service cleanup, after-test hooks, and
     * final assertions for root-level tests.
     * <p>
     * Every cleanup step runs even when an earlier one fails. The first failure is rethrown with the
     * later ones attached as suppressed exceptions. Final assertions are executed only when all
     * cleanup steps succeeded.
     *
     * @param t the test being cleaned up
     * @throws Exception if an error occurs during cleanup
     */
    private void afterConsumer(Test t) throws Exception {
        Failure failures = new Failure();
        try {
            testHookRunner.after(t, failures);
            failures.run(() -> initializationService.afterTest(t));
            for (AfterTest afterTest : afterTests) {
                failures.run(() -> afterTest.after(t));
            }
            failures.throwIfFailed();
            if (t.getParentTest() == null) {
                assertion.afterTests(t);
            }
        } finally {
            stubCallRegistry.remove(t);
        }
    }

    /**
     * Searches for a stub call matching the specified criteria in the active stub map.
     * <p>
     * The map looks for a StubCall with the given stub name and method name, checking blocks
     * from the current test up to the root and preserving declaration order inside each test.
     * Arguments are compared with {@link ObjectComparisonService} unless argument matching is
     * disabled for the stub call. The first matching stub call found is returned and marked as used.
     *
     * @param stubName the name of the stub to search for
     * @param method   the method name to match
     * @param args     the list of arguments to match against the stub call
     * @return the matching StubCall if found, or null if no match is found
     */
    public StubCall search(String stubName, String method, List<Object> args) {
        List<StubCall> stubCalls = stubCallRegistry.get(stubName, method);
        if (stubCalls == null) {
            return null;
        }
        for (int i = stubCalls.size() - 1; i >= 0; i--) {
            StubCall stubCall = stubCalls.get(i);
            if (matchesArguments(stubCall, args)) {
                stubCall.setUsed(true);
                return stubCall;
            }
        }
        return null;
    }

    private boolean matchesArguments(StubCall stub, List<Object> args) {
        if (stub.isDisabled() || stub.isAnyArgs()) {
            return true;
        }
        List<Object> expected = stub.getArgs();
        if (expected == null || args == null) {
            return expected == args;
        }
        if (expected.size() != args.size()) {
            return false;
        }
        for (int i = 0; i < expected.size(); i++) {
            Object expectedArg = expected.get(i);
            Object actualArg = args.get(i);
            if (expectedArg instanceof StubArgMatcher matcher) {
                if (!matcher.matches(actualArg)) {
                    return false;
                }
            } else if (expectedArg != actualArg && !objectComparisonService.isEquals(expectedArg, actualArg)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Adds a stub call to the current test's stub call list.
     * <p>
     * Stub calls are used to track and verify method calls on stubbed objects
     * during test execution.
     *
     * @param stubCall the stub call to add to the current test
     */
    public void addStubCall(StubCall stubCall) {
        test.getStubCall().add(stubCall);
        stubCallRegistry.append(stubCall);
    }

    /**
     * Aligns actual messages to the order defined in expected messages using multiset matching.
     * Every message is serialized exactly once; unmatched actual messages are appended at the
     * end in a deterministic (canonical) order.
     *
     * @param expectedMessages expected messages in the order they are defined in the test file
     * @param actualMessages   captured messages in their arrival order
     * @return actual messages aligned to the expected order
     * @throws Exception if a message cannot be serialized to a canonical form
     */
    private List<AbstractMessage> alignActualToExpected(List<AbstractMessage> expectedMessages,
                                                        List<AbstractMessage> actualMessages) throws Exception {
        if (actualMessages == null || actualMessages.isEmpty()) {
            return actualMessages;
        }
        Map<String, ArrayDeque<AbstractMessage>> actualByKey = groupActualByKey(actualMessages);
        if (expectedMessages == null || expectedMessages.isEmpty()) {
            return sortedRemaining(actualByKey);
        }
        List<AbstractMessage> aligned = new ArrayList<>(actualMessages.size());
        for (AbstractMessage expected : expectedMessages) {
            String expectedKey = getMessageKey(expected);
            ArrayDeque<AbstractMessage> sameKey = actualByKey.get(expectedKey);
            if (sameKey == null || sameKey.isEmpty()) {
                continue;
            }
            aligned.add(sameKey.pollFirst());
        }
        aligned.addAll(sortedRemaining(actualByKey));
        return aligned;
    }

    /**
     * Serializes each actual message exactly once and groups messages with equal keys into
     * a queue, preserving their arrival order.
     *
     * @param actualMessages captured messages in their arrival order
     * @return actual messages grouped by their canonical key
     * @throws Exception if a message cannot be serialized to a canonical form
     */
    private Map<String, ArrayDeque<AbstractMessage>> groupActualByKey(List<AbstractMessage> actualMessages)
            throws Exception {
        Map<String, ArrayDeque<AbstractMessage>> messagesByKey = new HashMap<>();
        for (AbstractMessage actual : actualMessages) {
            String key = getMessageKey(actual);
            messagesByKey.computeIfAbsent(key, k -> new ArrayDeque<>()).add(actual);
        }
        return messagesByKey;
    }

    /**
     * Restores the canonical order of unmatched messages: keys in ascending order and arrival
     * order inside each key. Equivalent to a stable sort by key of the whole list.
     *
     * @param messagesByKey messages grouped by their canonical key
     * @return messages in canonical order
     */
    private List<AbstractMessage> sortedRemaining(Map<String, ArrayDeque<AbstractMessage>> messagesByKey) {
        List<String> keys = new ArrayList<>(messagesByKey.keySet());
        keys.sort(Comparator.naturalOrder());
        List<AbstractMessage> sorted = new ArrayList<>();
        for (String key : keys) {
            sorted.addAll(messagesByKey.get(key));
        }
        return sorted;
    }

    /**
     * Builds a canonical string key of a message exactly as it is seen by the assertion:
     * the message is wrapped into a dummy test part and serialized by the current test mapper.
     *
     * @param message message to build the key for
     * @return canonical string representation of the message
     * @throws Exception if the message cannot be serialized
     */
    private String getMessageKey(AbstractMessage message) throws Exception {
        TestPart wrapper = new TestPart();
        wrapper.setOutboundMessages(List.of(message));
        return testMapper.getSingleTestAsString(wrapper);
    }
}
