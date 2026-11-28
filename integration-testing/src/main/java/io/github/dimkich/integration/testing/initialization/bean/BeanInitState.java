package io.github.dimkich.integration.testing.initialization.bean;

import io.github.dimkich.integration.testing.initialization.TestInitState;
import lombok.Getter;
import lombok.ToString;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Represents the state of bean initialization for integration tests.
 * This class maintains a collection of bean method calls that need to be invoked
 * during test initialization, and provides operations for merging and copying state.
 *
 * <p>Bean initialization state is used to track which beans and methods should be
 * executed before running tests. The state can be merged from multiple initialization
 * configurations and copied for state management purposes.
 *
 * <p>The calls are stored in a {@link LinkedHashSet} to maintain insertion order
 * while ensuring uniqueness of bean method configurations.
 *
 * @author dimkich
 * @see TestInitState
 * @see BeanInit
 * @see BeanInit.BeanMethod
 * @see BeanInitSetup
 */
@Getter
@ToString
public class BeanInitState implements TestInitState<BeanInitState> {
    /**
     * Bean method calls to invoke during test initialization.
     * The set maintains insertion order and ensures uniqueness of bean method configurations.
     */
    private final Set<BeanInit.BeanMethod> calls = new LinkedHashSet<>();

    /**
     * Merges this state with another state instance.
     * All bean method calls from the provided state are added to this state's collection.
     * Duplicate calls (based on set semantics) are automatically handled by the underlying set.
     *
     * @param state the state to merge with this state (must not be null)
     * @return this state instance after merging, for method chaining
     */
    @Override
    public BeanInitState merge(BeanInitState state) {
        calls.addAll(state.calls);
        return this;
    }

    /**
     * Creates a deep copy of this state instance.
     * The copy contains all the same bean method calls as the original state,
     * but modifications to the copy will not affect the original state.
     *
     * @return a new {@link BeanInitState} instance that is a copy of this state
     */
    @Override
    public BeanInitState copy() {
        BeanInitState state = new BeanInitState();
        state.calls.addAll(calls);
        return state;
    }
}
