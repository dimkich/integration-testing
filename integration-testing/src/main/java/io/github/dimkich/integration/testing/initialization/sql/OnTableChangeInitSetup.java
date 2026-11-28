package io.github.dimkich.integration.testing.initialization.sql;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.BeanMethodInvoker;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import io.github.dimkich.integration.testing.initialization.InitSetup;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService;
import io.github.dimkich.integration.testing.storage.sql.table.Table;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Map;

/**
 * Applies {@link OnTableChangeInit}: for every table in scope whose database revision is ahead of
 * the acknowledged cache revision it invokes the configured bean method and acknowledges the
 * synchronization.
 *
 * <p>Runs after {@link SqlStorageInitSetup} (order 3000) and after {@link
 * io.github.dimkich.integration.testing.initialization.bean.BeanInitSetup} (order 10000), so the
 * actions see the data of all storages already applied.
 */
@Slf4j
@RequiredArgsConstructor
public class OnTableChangeInitSetup implements InitSetup<OnTableChangeInit, OnTableChangeInitState> {
    private final TestDataStorages testDataStorages;
    private final BeanMethodInvoker beanMethodInvoker;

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
    public void apply(OnTableChangeInitState oldState, OnTableChangeInitState newState, Test test) throws Exception {
        StubAnswer.enable(() -> {
            for (Map.Entry<SQLDataStorageService, List<OnTableChangeInit.TableChangeAction>> entry
                    : newState.getActionsByStorage().entrySet()) {
                SQLDataStorageService storage = entry.getKey();
                for (OnTableChangeInit.TableChangeAction action : entry.getValue()) {
                    Table table = storage.resolveTable(action.getTableName());
                    if (!storage.isTableStale(table)) {
                        continue;
                    }
                    log.debug("OnTableChange for storage '{}', table '{}'",
                            storage.getName(), table);
                    invokeAction(action);
                    storage.acknowledgeTableSync(table);
                }
            }
        });
    }

    private void invokeAction(OnTableChangeInit.TableChangeAction action) throws InvocationTargetException {
        beanMethodInvoker.invoke(action);
    }

    /**
     * Table-change actions are actions, not a state inherited by the following parts:
     * every part executes only the inits declared for that part.
     *
     * @return {@code false}
     */
    @Override
    public boolean isStateful() {
        return false;
    }

    @Override
    public Integer getOrder() {
        return 11000;
    }
}
