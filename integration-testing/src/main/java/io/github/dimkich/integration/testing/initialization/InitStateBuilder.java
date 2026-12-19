package io.github.dimkich.integration.testing.initialization;

import eu.ciechanowiec.sneakyfun.SneakyFunction;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.TestContainer;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

/**
 * Builds the stack of init states while a test tree is being executed: collects {@code init}
 * declarations by expansion level, attaches stateful inits without an explicit {@code applyTo} to
 * their declaring test, converts and merges the declarations into {@link TestInitState}s and applies
 * state changes between tests.
 *
 * <p>{@link AddBuilder} is used when descending into a test and {@link RemoveBuilder} when leaving
 * it. Every init level gets its own state, tagged with the element that declared it, so states can
 * be applied incrementally and stay in scope until that element is left.
 *
 * @param <T> init declaration type
 * @param <S> init state type
 */
@Slf4j
@RequiredArgsConstructor
public class InitStateBuilder<T extends TestInit, S extends TestInitState<S>> {
    private final static TestContainer TEST = new TestContainer();

    private final InitSetup<T, S> initSetup;
    private final Deque<S> stateStack = new ArrayDeque<>();
    private final Deque<Test> testStack = new ArrayDeque<>();
    private final Map<T, S> initsToStatesCache = new HashMap<>();

    private final CursorStack<T> testContainerInits = new CursorStack<>();
    private final CursorStack<T> testCaseInits = new CursorStack<>();
    private final CursorStack<T> testPartInits = new CursorStack<>();
    private final SegmentedList<T, Test> testInits = new SegmentedList<>();
    @Getter
    private final AddBuilder addBuilder = new AddBuilder();
    @Getter
    private final RemoveBuilder removeBuilder = new RemoveBuilder();
    private S currentState;

    /**
     * Clears the accumulated state and test stacks.
     */
    public void clear() {
        stateStack.clear();
        testStack.clear();
        initsToStatesCache.clear();
        testContainerInits.clear();
        testCaseInits.clear();
        testPartInits.clear();
        testInits.clear();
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

    private CursorStack<T> getInits(Test.Type type) {
        return switch (type) {
            case TestContainer -> testContainerInits;
            case TestCase -> testCaseInits;
            case TestPart -> testPartInits;
        };
    }

    /**
     * Whether the init is kept in a level cursor and expanded to every test of that level.
     * A stateful init without an explicit {@code applyTo} is attached directly to its declaring
     * test: its state frame stays in scope until that test is left, so nested containers must not
     * re-read the declaration.
     *
     * @param init init declaration
     * @return true if the init is routed through a level cursor
     */
    boolean isCursorRouted(T init) {
        return init.getApplyTo() != null || !initSetup.isStateful();
    }

    /**
     * Collects init declarations while the builder descends into the test tree.
     */
    public class AddBuilder {
        /**
         * Adds all inits declared for the given test element.
         *
         * @param test test element being entered
         */
        public void add(Test test) {
            testInits.addAll(getInits(test.getType()).readFromCursor());
        }

        /**
         * Attaches a single init declaration: a stateful init without an explicit {@code applyTo}
         * is added to the declaring test directly, everything else is deferred in the cursor of
         * the level it belongs to.
         *
         * @param init init declaration
         */
        public void add(T init) {
            if (!isCursorRouted(init)) {
                testInits.add(init);
                return;
            }
            getInits(init.getApplyToOrDefault()).push(init);
        }

        /**
         * Converts the collected inits into states and pushes them onto the stacks; applies the
         * resulting state to the setup when it differs from the current one.
         *
         * @param test test element the current segment belongs to
         * @throws Exception if the init setup fails
         */
        public void build(Test test) throws Exception {
            testInits.finishSegment(test);
            if (test.isContainer()) {
                return;
            }
            if (!testInits.isEmpty()) {
                if (stateStack.isEmpty()) {
                    stateStack.add(initSetup.defaultState());
                    testStack.add(TEST);
                    if (currentState == null) {
                        currentState = stateStack.getLast();
                    }
                    log.debug("init state initialized, current state {}", currentState);
                }

                S state = stateStack.getLast();
                if (test.getType() == Test.Type.TestPart && !test.isFirstLeaf()) {
                    state = initSetup.isStateful() ? currentState : initSetup.defaultState();
                }
                for (int i = 0; i < testInits.getSegmentCount(); i++) {
                    List<T> inits = testInits.getSegment(i);
                    if (!inits.isEmpty()) {
                        state = state.copy();
                        for (T init : inits) {
                            state = state.merge(initsToStatesCache.computeIfAbsent(init,
                                    SneakyFunction.sneaky(initSetup::convert)));
                        }
                    }
                    if (log.isDebugEnabled()) {
                        log.debug("init state added");
                        log.debug("test = {}", testInits.getSegmentData(i).getName());
                        log.debug("state = {}", state);
                    }
                    stateStack.add(state);
                    testStack.add(testInits.getSegmentData(i));
                }
                testInits.clear();
                testContainerInits.resetCursor();
                testCaseInits.resetCursor();
                testPartInits.resetCursor();
            } else if (test.getType() == Test.Type.TestPart && !test.isFirstLeaf()) {
                return;
            }

            if (currentState != null && !stateStack.isEmpty() && currentState != stateStack.getLast()) {
                try {
                    initSetup.apply(initSetup.isStateful() ? currentState : null,
                            stateStack.getLast(), test);
                } finally {
                    currentState = stateStack.getLast();
                }
                log.debug("init state applied, current state {}", currentState);
            }
        }
    }

    /**
     * Removes init declarations and states while the builder leaves the test tree.
     */
    public class RemoveBuilder {
        /**
         * Removes an init declaration from the cursor of its level. A directly attached init
         * is not kept in a cursor, so there is nothing to remove.
         *
         * @param init init declaration to remove
         */
        public void remove(T init) {
            if (!isCursorRouted(init)) {
                return;
            }
            assert init.equals(getInits(init.getApplyToOrDefault()).pop());
        }

        /**
         * Pops the state and the test element pushed when entering the given test. When the root
         * test is left, applies the default state, so global changes do not leak outside the test
         * tree.
         *
         * @param test test element being left
         * @throws Exception if applying the default state fails
         */
        public void build(Test test) throws Exception {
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
}
