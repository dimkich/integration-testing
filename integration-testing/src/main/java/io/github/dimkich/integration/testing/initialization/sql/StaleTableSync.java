package io.github.dimkich.integration.testing.initialization.sql;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.BeanMethodInvoker;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import io.github.dimkich.integration.testing.initialization.InitializationStep;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.RequiredArgsConstructor;

/**
 * Synchronizes stale SQL tables on every executable leaf after {@link OnTableChangeInitSetup}
 * (order 11000) has applied the current table-change triggers.
 *
 * <p>Runs inside {@link StubAnswer#enable} so reload methods invoked by the configured actions are
 * recorded like other initialization calls. Containers are skipped; an executable leaf runs the
 * synchronization even when its initialization state did not change.
 */
@RequiredArgsConstructor
public class StaleTableSync implements InitializationStep {
    private final TestDataStorages testDataStorages;
    private final BeanMethodInvoker beanMethodInvoker;

    /**
     * Order of the synchronization step: immediately after {@link OnTableChangeInitSetup}.
     *
     * @return the order value {@code 12000}
     */
    @Override
    public int getOrder() {
        return 12000;
    }

    /**
     * Synchronizes stale tables of all SQL storages for the given test element.
     *
     * @param test test element being entered
     */
    @Override
    public void before(Test test) {
        if (test.isContainer()) {
            return;
        }
        TestTimings.measure("case.before.sync.staleTables", () -> StubAnswer.enable(() -> {
            for (SQLDataStorageService storage : testDataStorages
                    .getTestDataStorages(SQLDataStorageService.class).toList()) {
                storage.syncStaleTables(beanMethodInvoker);
            }
        }));
    }
}
