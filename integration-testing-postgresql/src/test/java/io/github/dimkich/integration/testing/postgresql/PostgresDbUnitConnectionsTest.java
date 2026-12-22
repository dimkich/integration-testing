package io.github.dimkich.integration.testing.postgresql;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.dbunit.DbUnitConfigCustomizer;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.dbunit.database.DatabaseConfig;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@EnableTestPostgreSQL
@SpringBootTest(classes = {PostgresTestConfig.class, PostgresDbUnitConnectionsTest.Config.class})
@ActiveProfiles("dbunit-connections")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class PostgresDbUnitConnectionsTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("postgresql-dbunit-connections.xml");
    }

    @Getter
    static class DbUnitConnectionsCapture implements DataSourceDbUnitCustomizerCapture {
        private final List<String> dataSourceOrder = new ArrayList<>();
        private final List<String> secondOrder = new ArrayList<>();
        private Integer dataSourceFirstBatchSize;
        private Integer dataSourceSecondBatchSize;
        private Integer dataSourceThirdBatchSize;
        private Integer dataSourceThirdFetchSize;
        private Integer secondBatchSize;
        private Integer secondFetchSize;
        private String secondEscapePattern;

        @Override
        public void captureFirst(String connectionName, DatabaseConfig config) {
            dataSourceOrder.add("first");
            dataSourceFirstBatchSize = (Integer) config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE);
        }

        @Override
        public void captureSecond(String connectionName, DatabaseConfig config) {
            dataSourceOrder.add("second");
            dataSourceSecondBatchSize = (Integer) config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE);
        }

        @Override
        public void captureThird(String connectionName, DatabaseConfig config) {
            dataSourceOrder.add("third");
            dataSourceThirdBatchSize = (Integer) config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE);
            dataSourceThirdFetchSize = (Integer) config.getProperty(DatabaseConfig.PROPERTY_FETCH_SIZE);
        }

        void captureSecondConnection(DatabaseConfig config) {
            secondOrder.add("secondConnection");
            secondBatchSize = (Integer) config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE);
            secondFetchSize = (Integer) config.getProperty(DatabaseConfig.PROPERTY_FETCH_SIZE);
            secondEscapePattern = (String) config.getProperty(DatabaseConfig.PROPERTY_ESCAPE_PATTERN);
        }
    }

    @RequiredArgsConstructor
    static class DbUnitConnectionsFacade {
        private final Map<String, PostgresDatabase> databases;

        public Object selectScalar(String connectionName, String sql) throws SQLException {
            PostgresDatabase database = databases.get(connectionName + "PostgresDatabase");
            if (database == null) {
                throw new IllegalArgumentException("Unknown connection: " + connectionName);
            }
            List<Object> values = database.query(sql, resultSet -> resultSet.getObject(1));
            return values.isEmpty() ? null : values.get(0);
        }
    }

    @Configuration
    @Import(DbUnitDataSourceCustomizersConfig.class)
    static class Config {
        @Bean
        DbUnitConnectionsCapture dbUnitConnectionsCapture() {
            return new DbUnitConnectionsCapture();
        }

        @Bean
        @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
        DbUnitConnectionsFacade dbUnitConnectionsFacade(Map<String, PostgresDatabase> databases) {
            return new DbUnitConnectionsFacade(databases);
        }

        @Bean
        DbUnitConfigCustomizer secondConnectionCustomizer(DbUnitConnectionsCapture capture) {
            return new SecondConnectionCustomizer(capture);
        }
    }

    @Order(5)
    static class SecondConnectionCustomizer extends ConnectionDbUnitConfigCustomizer {
        private final DbUnitConnectionsCapture capture;

        SecondConnectionCustomizer(DbUnitConnectionsCapture capture) {
            super("second");
            this.capture = capture;
        }

        @Override
        public void customize(DatabaseConfig config) {
            capture.captureSecondConnection(config);
            config.setProperty(DatabaseConfig.PROPERTY_BATCH_SIZE, 5555);
        }
    }
}
