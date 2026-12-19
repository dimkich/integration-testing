package io.github.dimkich.integration.testing.initialization;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.Getter;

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
public class InitStateBuilder<T extends TestInit, S extends TestInitState<S>> {
    private final InitSetup<T, S> initSetup;
    private final InitStateStack<T, S> states;

    private final CursorStack<T> testContainerInits = new CursorStack<>();
    private final CursorStack<T> testCaseInits = new CursorStack<>();
    private final CursorStack<T> testPartInits = new CursorStack<>();
    private final CursorStack<T> testLeafInits = new CursorStack<>();
    private final SegmentedList<T, Test> testInits = new SegmentedList<>();
    @Getter
    private final AddBuilder addBuilder = new AddBuilder();
    @Getter
    private final RemoveBuilder removeBuilder = new RemoveBuilder();

    public InitStateBuilder(InitSetup<T, S> initSetup) {
        this.initSetup = initSetup;
        this.states = new InitStateStack<>(initSetup);
    }

    /**
     * Clears the accumulated state and test stacks.
     */
    public void clear() {
        states.clear();
        testContainerInits.clear();
        testCaseInits.clear();
        testPartInits.clear();
        testLeafInits.clear();
        testInits.clear();
    }

    /**
     * Marks the current state as modified: the next change creates a copy instead of mutating the
     * state shared with the stack.
     *
     * @return the current (possibly copied) state
     */
    public S changeCurrentStatus() {
        return states.changeCurrentStatus();
    }

    /**
     * Rewinds every level cursor to the beginning, so the next test element reads all active
     * declarations of its level again.
     */
    public void resetCursors() {
        testContainerInits.resetCursor();
        testCaseInits.resetCursor();
        testPartInits.resetCursor();
        testLeafInits.resetCursor();
    }

    /**
     * Builds the init states for the given test element and records a timing mark.
     *
     * @param test test element being entered
     * @throws Exception if an init setup fails
     */
    public void beforeTest(Test test) throws Exception {
        String name = initSetup.getTestCaseInitClass().getSimpleName();
        if (TestTimings.isEnabled()) {
            long setupStart = TestTimings.start();
            try {
                addBuilder.build(test);
            } finally {
                TestTimings.stop("case.before.init.setup." + name, setupStart);
            }
        } else {
            addBuilder.build(test);
        }
    }

    private CursorStack<T> getInits(Test.Scope scope) {
        return switch (scope) {
            case TestContainer -> testContainerInits;
            case TestCase -> testCaseInits;
            case TestPart -> testPartInits;
            case TestLeaf -> testLeafInits;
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
            testInits.addAll(getInits(test.getScope()).readFromCursor());
            if (!test.isContainer()) {
                testInits.addAll(testLeafInits.readFromCursor());
            }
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
            int ancestorSegmentCount = testInits.getSegmentCount();
            testInits.finishSegment(test);
            if (test.isContainer()) {
                return;
            }
            if (testInits.isEmpty() && test.getScope() == Test.Scope.TestPart && !test.isFirstLeaf()) {
                return;
            }
            try {
                states.apply(test, testInits, ancestorSegmentCount);
                testInits.clear();
            } finally {
                resetCursors();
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
            states.remove(test);
        }
    }
}
