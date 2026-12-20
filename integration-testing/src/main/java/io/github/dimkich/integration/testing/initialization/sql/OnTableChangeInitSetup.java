package io.github.dimkich.integration.testing.initialization.sql;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.initialization.InitSetup;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService;
import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * Applies {@link OnTableChangeInit}: stores the configured table-change actions on the SQL
 * storage or clears them when the storage is no longer in the effective state.
 *
 * <p>Runs after {@link SqlStorageInitSetup} (order 3000) and after the declarative
 * {@code <before>} hooks (order 10000). Synchronization of stale tables is performed separately by
 * {@link StaleTableSync} (order 12000), so this setup only manages the trigger state.
 */
@RequiredArgsConstructor
public class OnTableChangeInitSetup extends InitSetup<OnTableChangeInit, OnTableChangeInitState> {
    private final TestDataStorages testDataStorages;

    @Override
    public Class<OnTableChangeInit> getTestCaseInitClass() {
        return OnTableChangeInit.class;
    }

    @Override
    public OnTableChangeInitState defaultState() {
        return new OnTableChangeInitState();
    }

    @Override
    public OnTableChangeInitState convert(OnTableChangeInit init) {
        SQLDataStorageService storage = testDataStorages.getTestDataStorage(init.getName(),
                SQLDataStorageService.class);
        OnTableChangeInitState state = new OnTableChangeInitState();
        state.put(storage, init.getOnTableChange() == null ? List.of() : init.getOnTableChange());
        return state;
    }

    @Override
    public void apply(OnTableChangeInitState oldState, OnTableChangeInitState newState, Test test) {
        oldState.clearActionsNotIn(newState);
        newState.applyActions();
    }

    @Override
    public int getOrder() {
        return 11000;
    }
}
