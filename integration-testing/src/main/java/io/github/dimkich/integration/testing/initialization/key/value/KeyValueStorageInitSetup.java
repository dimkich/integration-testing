package io.github.dimkich.integration.testing.initialization.key.value;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.initialization.InitSetup;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import io.github.dimkich.integration.testing.storage.keyvalue.KeyValueDataStorage;
import lombok.RequiredArgsConstructor;

/**
 * Implementation of {@link InitSetup} for key-value storage initialization in integration tests.
 * <p>
 * A declaration is the complete content of the storage, like the declarations of the other
 * storage modules. When a container or case is entered, the framework removes the entries absent
 * from the declared map and loads the declared entries, so keys left by a previous test do not
 * leak into the next one. A declaration inside a test part only adds or updates its own keys and
 * never removes anything. An empty declaration declares the storage empty.
 * <p>
 * The accumulated declarations are applied by {@link KeyValueStorageInitState#apply}: the setup
 * only decides whether the current test makes the declaration authoritative.
 *
 * @author dimkich
 * @see InitSetup
 * @see KeyValueStorageInit
 * @see KeyValueStorageInitState
 * @see KeyValueDataStorage
 * @see TestDataStorages
 */
@RequiredArgsConstructor
public class KeyValueStorageInitSetup implements InitSetup<KeyValueStorageInit, KeyValueStorageInitState> {
    /**
     * The test data storages registry used to retrieve storage instances.
     */
    private final TestDataStorages testDataStorages;

    /**
     * Returns the class of test initialization configuration that this setup handles.
     *
     * @return the {@link KeyValueStorageInit} class
     */
    @Override
    public Class<KeyValueStorageInit> getTestCaseInitClass() {
        return KeyValueStorageInit.class;
    }

    /**
     * Declares every registered key-value storage empty, so a test that does not declare one
     * starts with an empty storage, the same way the S3 setup manages every storage.
     *
     * @return a state with an empty declaration for every key-value storage
     */
    @Override
    public KeyValueStorageInitState defaultState() {
        KeyValueStorageInitState state = new KeyValueStorageInitState();
        testDataStorages.getTestDataStorages(KeyValueDataStorage.class)
                .forEach(storage -> state.merge(KeyValueStorageInitState.empty(storage)));
        return state;
    }

    /**
     * Converts a {@link KeyValueStorageInit} configuration into a {@link KeyValueStorageInitState} object.
     * This method retrieves the storage instance by name from the test data storages registry
     * and creates a state object containing the storage and its declared content.
     *
     * @param init the key-value storage initialization configuration to convert
     * @return a state object containing the storage instance and its initialization state
     */
    @Override
    public KeyValueStorageInitState convert(KeyValueStorageInit init) {
        KeyValueDataStorage storage = testDataStorages.getTestDataStorage(init.getName(), KeyValueDataStorage.class);
        return KeyValueStorageInitState.of(storage, init);
    }

    /**
     * Applies the new state. At a container or case boundary the declaration is authoritative;
     * a declaration inside a test part only adds or updates its own entries.
     *
     * @param oldState the previous state, used as the baseline of an additive part apply
     * @param newState the new state containing storage configurations to apply
     * @param test     the test to apply the initialization to
     * @throws Exception if applying the declaration fails
     */
    @Override
    public void apply(KeyValueStorageInitState oldState, KeyValueStorageInitState newState, Test test) throws Exception {
        newState.apply(oldState, isFullApply(test));
    }

    /**
     * Whether the state is the full declaration of a container or case.
     * <p>
     * The framework defers a case with parts to its first part, so a case declaration is applied
     * at that first part and remains authoritative. A first part that declares only its own
     * entries stays additive, like any other part.
     *
     * @param test test the state is applied to
     * @return true for a container/case boundary, false for a part declaration
     */
    private static boolean isFullApply(Test test) {
        if (test.getScope() != Test.Scope.TestPart) {
            return true;
        }
        if (!test.isFirstLeaf()) {
            return false;
        }
        return declaresKeyValue(test.getParentTest()) || !declaresKeyValue(test);
    }

    /**
     * Whether the test declares a key-value storage init directly.
     *
     * @param test test to inspect, may be {@code null}
     * @return true when the test has a {@link KeyValueStorageInit} declaration
     */
    private static boolean declaresKeyValue(Test test) {
        return test != null && test.getInits().stream().anyMatch(KeyValueStorageInit.class::isInstance);
    }

    /**
     * Returns the execution order for this setup relative to other initialization setups.
     * <p>
     * Returns 4000, which places this setup in the middle of the execution order,
     * allowing earlier initializations (like date/time with order 0) to occur first,
     * but before later initializations (such as bean initialization with order 10000).
     * Lower order values are executed before higher ones.
     *
     * @return the order value {@code 4000}
     */
    @Override
    public Integer getOrder() {
        return 4000;
    }
}
