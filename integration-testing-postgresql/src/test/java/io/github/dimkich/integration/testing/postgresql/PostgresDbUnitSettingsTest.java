package io.github.dimkich.integration.testing.postgresql;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import lombok.Getter;
import org.dbunit.database.DatabaseConfig;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

@EnableTestPostgreSQL
@SpringBootTest(classes = {PostgresTestConfig.class, PostgresDbUnitSettingsTest.Config.class})
@ActiveProfiles("dbunit-settings")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class PostgresDbUnitSettingsTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("postgresql-dbunit-settings.xml");
    }

    @Getter
    static class DbUnitConfigCapture implements DataSourceDbUnitCustomizerCapture {
        private final List<String> order = new ArrayList<>();
        private final List<String> connectionNames = new ArrayList<>();
        private Boolean allowEmptyFields;
        private Boolean batchedStatements;
        private Boolean datatypeWarning;
        private Boolean qualifiedTableNames;
        private Integer batchSize;
        private Integer fetchSize;
        private String escapePattern;
        private String[] tableType;
        private Class<?> datatypeFactoryClass;
        private Boolean skipOracleRecycleBinTables;
        private Integer batchSizeSeenBySecond;
        private Integer batchSizeSeenByThird;
        private Integer fetchSizeSeenByThird;

        @Override
        public void captureFirst(String connectionName, DatabaseConfig config) {
            connectionNames.add(connectionName);
            order.add("first");
            allowEmptyFields = (Boolean) config.getProperty(DatabaseConfig.FEATURE_ALLOW_EMPTY_FIELDS);
            batchedStatements = (Boolean) config.getProperty(DatabaseConfig.FEATURE_BATCHED_STATEMENTS);
            datatypeWarning = (Boolean) config.getProperty(DatabaseConfig.FEATURE_DATATYPE_WARNING);
            qualifiedTableNames = (Boolean) config.getProperty(DatabaseConfig.FEATURE_QUALIFIED_TABLE_NAMES);
            batchSize = (Integer) config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE);
            fetchSize = (Integer) config.getProperty(DatabaseConfig.PROPERTY_FETCH_SIZE);
            escapePattern = (String) config.getProperty(DatabaseConfig.PROPERTY_ESCAPE_PATTERN);
            tableType = (String[]) config.getProperty(DatabaseConfig.PROPERTY_TABLE_TYPE);
            datatypeFactoryClass = config.getProperty(DatabaseConfig.PROPERTY_DATATYPE_FACTORY).getClass();
            skipOracleRecycleBinTables =
                    (Boolean) config.getProperty(DatabaseConfig.FEATURE_SKIP_ORACLE_RECYCLEBIN_TABLES);
        }

        @Override
        public void captureSecond(String connectionName, DatabaseConfig config) {
            connectionNames.add(connectionName);
            order.add("second");
            batchSizeSeenBySecond = (Integer) config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE);
        }

        @Override
        public void captureThird(String connectionName, DatabaseConfig config) {
            connectionNames.add(connectionName);
            order.add("third");
            batchSizeSeenByThird = (Integer) config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE);
            fetchSizeSeenByThird = (Integer) config.getProperty(DatabaseConfig.PROPERTY_FETCH_SIZE);
        }

        public String getTableTypeText() {
            return tableType == null ? null : String.join(",", tableType);
        }

        public String getDatatypeFactoryClassName() {
            return datatypeFactoryClass == null ? null : datatypeFactoryClass.getSimpleName();
        }
    }

    @Configuration
    @Import(DbUnitDataSourceCustomizersConfig.class)
    static class Config {
        @Bean
        DbUnitConfigCapture dbUnitConfigCapture() {
            return new DbUnitConfigCapture();
        }
    }
}
