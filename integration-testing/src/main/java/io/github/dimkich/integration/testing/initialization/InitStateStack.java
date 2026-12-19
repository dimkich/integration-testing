package io.github.dimkich.integration.testing.initialization;

import eu.ciechanowiec.sneakyfun.SneakyFunction;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.TestContainer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Holds the stack of init states while the test tree is traversed: converts and merges init
 * declarations into states, applies state transitions and rolls the stack back when applying a
 * test fails.
 *
 * @param <T> init declaration type
 * @param <S> init state type
 */
@Slf4j
@RequiredArgsConstructor
public class InitStateStack<T extends TestInit, S extends TestInitState<S>> {
    private static final Test TEST = new TestContainer();

    private final InitSetup<T, S> initSetup;
    private final Deque<S> stateStack = new ArrayDeque<>();
    private final Deque<Test> testStack = new ArrayDeque<>();
    private final Map<T, S> initsToStatesCache = new HashMap<>();
    private S currentState;

    /**
     * Clears all accumulated states and cached conversions.
     */
    public void clear() {
        stateStack.clear();
        testStack.clear();
        initsToStatesCache.clear();
        currentState = null;
    }

    /**
     * Marks the current state as modified: the next change creates a copy instead of mutating the
     * state shared with the stack.
     * <p>
     * Storage diffs run in parallel on the shared pool, and a storage reports its initialization
     * status through this method. The copy must be created only once, otherwise two storages of
     * the same type would receive different copies and the builder would keep only the last one.
     *
     * @return the current (possibly copied) state
     */
    public synchronized S changeCurrentStatus() {
        if (!stateStack.isEmpty() && currentState == stateStack.getLast()) {
            currentState = currentState.copy();
        }
        return currentState;
    }

    /**
     * Converts the collected init segments into states and pushes them onto the stacks, then
     * applies the resulting state to the setup when it differs from the current one. On failure
     * every pushed frame is rolled back and the collector is truncated to its inherited segments.
     *
     * @param test                 test element the current segment belongs to
     * @param testInits            collected init segments, including inherited segments
     * @param ancestorSegmentCount number of segments inherited from ancestors
     * @throws Exception if conversion or applying the state fails
     */
    public void apply(Test test, SegmentedList<T, Test> testInits, int ancestorSegmentCount) throws Exception {
        if (testInits.isEmpty()) {
            applyCurrentState(test);
            return;
        }
        int stateStackSize = stateStack.size();
        int testStackSize = testStack.size();
        S previousCurrentState = currentState;
        try {
            pushSegments(test, testInits);
            applyCurrentState(test);
        } catch (Exception | Error e) {
            rollback(stateStackSize, testStackSize, previousCurrentState);
            testInits.truncateToSegments(ancestorSegmentCount);
            throw e;
        }
    }

    /**
     * Converts and merges every collected segment and pushes its state frame.
     *
     * @param test      test element the current segment belongs to
     * @param testInits collected init segments
     */
    public void pushSegments(Test test, SegmentedList<T, Test> testInits) {
        if (stateStack.isEmpty()) {
            stateStack.add(initSetup.defaultState());
            testStack.add(TEST);
            if (currentState == null) {
                currentState = stateStack.getLast();
            }
            log.debug("init state initialized, current state {}", currentState);
        }
        S state = initialStateFor(test);
        for (int i = 0; i < testInits.getSegmentCount(); i++) {
            state = mergeSegment(state, testInits.getSegment(i));
            if (log.isDebugEnabled()) {
                log.debug("init state added");
                log.debug("test = {}", testInits.getSegmentData(i).getName());
                log.debug("state = {}", state);
            }
            stateStack.add(state);
            testStack.add(testInits.getSegmentData(i));
        }
    }

    /**
     * Returns the starting state for the next segment: the top state of the stack, or the
     * accumulated current state for a non-first part of a stateful setup.
     *
     * @param test test element the current segment belongs to
     * @return starting state
     */
    public S initialStateFor(Test test) {
        if (test.getScope() == Test.Scope.TestPart && !test.isFirstLeaf()) {
            return initSetup.isStateful() ? currentState : initSetup.defaultState();
        }
        return stateStack.getLast();
    }

    /**
     * Converts and merges the declarations of one segment into the given state.
     *
     * @param state starting state
     * @param inits init declarations of the segment
     * @return state with the declarations merged
     */
    public S mergeSegment(S state, List<T> inits) {
        if (inits.isEmpty()) {
            return state;
        }
        S merged = state.copy();
        for (T init : inits) {
            merged = merged.merge(initsToStatesCache.computeIfAbsent(init,
                    SneakyFunction.sneaky(initSetup::convert)));
        }
        return merged;
    }

    /**
     * Applies the top state of the stack when it differs from the current state.
     *
     * @param test test element the state is applied to
     * @throws Exception if applying the state fails
     */
    public void applyCurrentState(Test test) throws Exception {
        if (currentState != null && !stateStack.isEmpty() && currentState != stateStack.getLast()) {
            initSetup.apply(initSetup.isStateful() ? currentState : null, stateStack.getLast(), test);
            currentState = stateStack.getLast();
            log.debug("init state applied, current state {}", currentState);
        }
    }

    /**
     * Rolls the stack back to the given sizes and restores the previous current state.
     *
     * @param stateStackSize       number of state frames to keep
     * @param testStackSize        number of test frames to keep
     * @param previousCurrentState current state to restore
     */
    public void rollback(int stateStackSize, int testStackSize, S previousCurrentState) {
        while (stateStack.size() > stateStackSize) {
            stateStack.removeLast();
        }
        while (testStack.size() > testStackSize) {
            testStack.removeLast();
        }
        currentState = previousCurrentState;
    }

    /**
     * Pops the state and test element pushed when entering the given test. When the root test is
     * left, applies the default state, so global changes do not leak outside the test tree.
     *
     * @param test test element being left
     * @throws Exception if applying the default state fails
     */
    public void remove(Test test) throws Exception {
        if (!testStack.isEmpty() && test == testStack.getLast()) {
            S state = stateStack.removeLast();
            log.debug("init state removed {}", state);
            testStack.removeLast();
        }
        if (test.getParentTest() == null && !stateStack.isEmpty()) {
            S defaultState = stateStack.getFirst();
            try {
                initSetup.apply(initSetup.isStateful() ? currentState : null, defaultState, test);
            } finally {
                currentState = defaultState;
            }
            log.debug("init state restored to default {}", defaultState);
        }
    }
}
