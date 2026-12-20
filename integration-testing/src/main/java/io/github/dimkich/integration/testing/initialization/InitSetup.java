package io.github.dimkich.integration.testing.initialization;

import io.github.dimkich.integration.testing.Test;

import java.util.List;
import java.util.ListIterator;

/**
 * Base class for setting up test initialization configurations.
 * Implementations handle the conversion of test initialization
 * configurations into state objects and apply those states to tests.
 * Every setup holds its {@link InitStateBuilder}, which manages the state stack and ordering.
 *
 * @param <T> the type of test initialization configuration
 * @param <S> the type of state object used by this setup
 */
public abstract class InitSetup<T extends TestInit, S extends TestInitState<S>> implements InitializationStep {
    private final InitStateBuilder<T, S> stateBuilder = new InitStateBuilder<>(this);

    /**
     * Applies the setup state before entering the given test element.
     *
     * @param test test element being entered
     */
    @Override
    public final void before(Test test) {
        stateBuilder.beforeTest(test);
    }

    /**
     * Cleans up the setup state when leaving the given test element.
     *
     * @param test     test element being left
     * @param failures shared failure collector of the after phase
     */
    @Override
    public final void after(Test test, Failure failures) {
        failures.run(() -> removeInits(test.getInits()));
        failures.run(() -> removeState(test));
        if (test.getParentTest() == null) {
            failures.run(this::clear);
        }
    }

    void clear() {
        stateBuilder.clear();
    }

    void addInits(Test test) {
        for (TestInit init : test.getInits()) {
            T typedInit = toInit(init);
            if (typedInit != null && stateBuilder.isCursorRouted(typedInit)) {
                stateBuilder.getAddBuilder().add(typedInit);
            }
        }
        stateBuilder.getAddBuilder().add(test);
        for (TestInit init : test.getInits()) {
            T typedInit = toInit(init);
            if (typedInit != null && !stateBuilder.isCursorRouted(typedInit)) {
                stateBuilder.getAddBuilder().add(typedInit);
            }
        }
    }

    private void removeInits(List<TestInit> inits) {
        ListIterator<TestInit> li = inits.listIterator(inits.size());
        while (li.hasPrevious()) {
            T typedInit = toInit(li.previous());
            if (typedInit != null) {
                stateBuilder.getRemoveBuilder().remove(typedInit);
            }
        }
    }

    private void removeState(Test test) throws Exception {
        stateBuilder.getRemoveBuilder().build(test);
    }

    S changeCurrentStatus() {
        return stateBuilder.changeCurrentStatus();
    }

    private T toInit(TestInit init) {
        Class<T> initClass = getTestCaseInitClass();
        return initClass.isInstance(init) ? initClass.cast(init) : null;
    }

    /**
     * Returns the class of the test initialization configuration that this setup handles.
     *
     * @return the class of the test initialization configuration type
     */
    public abstract Class<T> getTestCaseInitClass();

    /**
     * Returns the default state for this setup.
     * This state is used when no previous state exists or as a base for merging.
     *
     * @return the default state instance
     */
    public abstract S defaultState();

    /**
     * Converts a test initialization configuration into a state object.
     *
     * @param init the test initialization configuration to convert
     * @return a state object representing the initialization configuration
     * @throws Exception if the conversion fails
     */
    public abstract S convert(T init) throws Exception;

    /**
     * Applies the state changes to a test.
     * This method is responsible for actually applying the state to the test environment.
     * A stateful setup receives both the previous and the new state; a stateless setup
     * receives only the new state and always gets {@code null} as the previous one.
     * <p>
     * When the root test of the tree is left, the method is called once more with the default
     * state as {@code newState}. A setup that changes global state, such as the default locale,
     * restores it in this transition, so a declaration in the root container does not leak
     * outside the test file.
     *
     * @param oldState the previous state, or {@code null} for a stateless setup
     * @param newState the new state to apply
     * @param test     the test to apply the state to
     * @throws Exception if applying the state fails
     */
    public abstract void apply(S oldState, S newState, Test test) throws Exception;

    /**
     * Whether the accumulated state is inherited by subsequent parts of a case.
     * A stateful setup receives both the previous and the new state and keeps its
     * declaring level. A stateless setup receives only the new state and expands
     * to the cases of the enclosing container (or to the declaring part when declared in a part).
     *
     * @return true if the state is inherited by the following parts
     */
    public boolean isStateful() {
        return true;
    }

    /**
     * Returns the order in which this setup should be executed relative to other steps.
     * Lower values are executed first. The default order is Integer.MAX_VALUE,
     * meaning setups without a specific order will be executed last.
     *
     * @return the order value for this setup
     */
    @Override
    public int getOrder() {
        return Integer.MAX_VALUE;
    }
}
