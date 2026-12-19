package io.github.dimkich.integration.testing.s3.initialization;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import io.github.dimkich.integration.testing.initialization.InitSetup;
import io.github.dimkich.integration.testing.s3.storage.S3DataStorage;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import lombok.RequiredArgsConstructor;

/**
 * Applies {@link S3StorageInit} declarations: creates the declared and configured buckets and
 * reconciles them with the declared seed objects.
 * <p>
 * A test case is restored from the declarations: the declared buckets and objects are created and
 * every other object and discovered bucket of the managed set is deleted. A test part only adds
 * the buckets and objects of its own declaration to the current state, so changes written by the
 * previous part survive.
 * <p>
 * The setup runs after date/time initialization and before bean initialization, so a test bean
 * that reads S3 during its own initialization already sees the seeded objects.
 */
@RequiredArgsConstructor
public class S3StorageInitSetup implements InitSetup<S3StorageInit, S3StorageInitState> {

    private final TestDataStorages testDataStorages;

    @Override
    public Class<S3StorageInit> getTestCaseInitClass() {
        return S3StorageInit.class;
    }

    /**
     * Declares every connection empty, so a case without declarations starts with empty managed
     * buckets, the same way the SQL setup starts with cleared tables.
     */
    @Override
    public S3StorageInitState defaultState() {
        S3StorageInitState state = new S3StorageInitState();
        testDataStorages.getTestDataStorages(S3DataStorage.class)
                .forEach(storage -> state.merge(S3StorageInitState.empty(storage)));
        return state;
    }

    @Override
    public S3StorageInitState convert(S3StorageInit init) {
        S3DataStorage storage = testDataStorages.getTestDataStorage(init.resolveName(), S3DataStorage.class);
        return S3StorageInitState.of(storage, init);
    }

    /**
     * Applies the new state. A test part receives only the objects it declares and never deletes,
     * every other test restores its declared state and deletes unexpected objects.
     * <p>
     * The apply runs inside the stub scope, so a test can stub the framework S3 client to simulate
     * transient storage errors during seeding, the same way bean and SQL init actions do.
     *
     * @param oldState previous state, used as the baseline of an additive part apply
     * @param newState declared state to apply
     * @param test     test the state is applied to
     * @throws Exception when S3 or the serde fails
     */
    @Override
    public void apply(S3StorageInitState oldState, S3StorageInitState newState, Test test) throws Exception {
        boolean part = test.getScope() == Test.Scope.TestPart;
        StubAnswer.enable(() -> newState.apply(oldState, !part));
    }

    @Override
    public Integer getOrder() {
        return 4000;
    }
}
