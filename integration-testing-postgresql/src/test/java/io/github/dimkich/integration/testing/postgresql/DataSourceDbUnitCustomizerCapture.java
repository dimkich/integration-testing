package io.github.dimkich.integration.testing.postgresql;

import org.dbunit.database.DatabaseConfig;

interface DataSourceDbUnitCustomizerCapture {
    void captureFirst(String connectionName, DatabaseConfig config);

    void captureSecond(String connectionName, DatabaseConfig config);

    void captureThird(String connectionName, DatabaseConfig config);
}
