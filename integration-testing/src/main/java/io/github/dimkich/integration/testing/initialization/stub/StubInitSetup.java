package io.github.dimkich.integration.testing.initialization.stub;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.StubCall;
import io.github.dimkich.integration.testing.initialization.InitSetup;
import io.github.dimkich.integration.testing.web.stub.WebStubCall;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementation of {@link InitSetup} for stub initialization in integration tests.
 * This class handles the setup and execution of stub reset operations during test execution.
 *
 * <p>Stub initialization allows test configurations to reset all stubs in the current test
 * and its parent test hierarchy. This is useful for ensuring clean stub state between
 * test runs and preventing stub interactions from one test from affecting another.
 *
 * <p>This setup implementation:
 * <ul>
 *   <li>Converts {@link StubInit} configurations into {@link StubInitState} objects</li>
 *   <li>Resets all {@link StubCall} and {@link WebStubCall} objects in the test hierarchy when
 *       requested</li>
 *   <li>Traverses the test hierarchy from the current test up to the root test</li>
 * </ul>
 *
 * <p>When {@code resetAll} is enabled, all stubs in the current test and all parent tests
 * are reset to their initial state, ensuring a clean slate for subsequent test execution.
 *
 * @author dimkich
 * @see InitSetup
 * @see StubInit
 * @see StubInitState
 * @see StubCall
 * @see WebStubCall
 */
@Slf4j
public class StubInitSetup implements InitSetup<StubInit, StubInitState> {
    /**
     * Returns the class of test initialization configuration that this setup handles.
     *
     * @return the {@link StubInit} class
     */
    @Override
    public Class<StubInit> getTestCaseInitClass() {
        return StubInit.class;
    }

    /**
     * Returns a default empty state for stub initialization.
     * This is used when no previous state exists or as a base for merging states.
     *
     * @return a new {@link StubInitState} instance with {@code resetAll} set to {@code false}
     */
    @Override
    public StubInitState defaultState() {
        return new StubInitState();
    }

    /**
     * Converts a {@link StubInit} configuration into a {@link StubInitState} object.
     * This method extracts the {@code resetAll} flag from the initialization configuration
     * and stores it in the state object.
     *
     * @param init the stub initialization configuration to convert
     * @return a state object containing the reset all flag
     */
    @Override
    public StubInitState convert(StubInit init) {
        return new StubInitState(init.getResetAll() != null && init.getResetAll());
    }

    /**
     * Applies the stub initialization state to a test by resetting all stubs when requested.
     *
     * <p>This method:
     * <ul>
     *   <li>Checks if {@code resetAll} is enabled in the new state</li>
     *   <li>If enabled, traverses the test hierarchy from the current test up to the root</li>
     *   <li>Resets all {@link StubCall} and {@link WebStubCall} objects found in each test in the
     *       hierarchy</li>
     *   <li>Logs debug information when resetting stubs</li>
     * </ul>
     *
     * <p>The {@code oldState} parameter is always {@code null} for this stateless setup:
     * stub resets are actions, not inherited state.
     *
     * @param oldState always {@code null} for a stateless setup
     * @param newState the new state containing the reset all flag
     * @param test     the test to apply the initialization to, starting point for hierarchy traversal
     */
    @Override
    public void apply(StubInitState oldState, StubInitState newState, Test test) {
        if (newState.isResetAll()) {
            log.debug("Stub init reset all stubs");
            while (test != null) {
                test.getStubCall().forEach(StubCall::reset);
                test.getWebStubCall().forEach(WebStubCall::reset);
                test = test.getParentTest();
            }
        }
    }

    /**
     * Stub reset is an action, not a state inherited by the following parts:
     * every part executes only the inits declared for that part.
     *
     * @return {@code false}
     */
    @Override
    public boolean isStateful() {
        return false;
    }
}
