package io.github.dimkich.integration.testing.postgresql;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.dbunit.DbUnitConfigCustomizer;
import lombok.Getter;
import lombok.Setter;
import org.dbunit.database.DatabaseConfig;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.stream.Stream;

@EnableTestPostgreSQL
@SpringBootTest(classes = {PostgresTestConfig.class, PostgresDbUnitOverridesTest.Config.class})
@ActiveProfiles("dbunit-overrides")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class PostgresDbUnitOverridesTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("postgresql-dbunit-overrides.xml");
    }

    @Getter
    @Setter
    static class BatchSizeCapture {
        private String connectionName;
        private Integer batchSize;
    }

    @Configuration
    static class Config {
        @Bean
        BatchSizeCapture batchSizeCapture() {
            return new BatchSizeCapture();
        }

        @Bean
        DbUnitConfigCustomizer batchSizeCaptureCustomizer(BatchSizeCapture capture) {
            return new BatchSizeCaptureCustomizer(capture);
        }
    }

    static class BatchSizeCaptureCustomizer extends ConnectionDbUnitConfigCustomizer {
        private final BatchSizeCapture capture;

        BatchSizeCaptureCustomizer(BatchSizeCapture capture) {
            super("dataSource");
            this.capture = capture;
        }

        @Override
        public void customize(DatabaseConfig config) {
            capture.setConnectionName(getConnectionName());
            capture.setBatchSize((Integer) config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE));
        }
    }
}
