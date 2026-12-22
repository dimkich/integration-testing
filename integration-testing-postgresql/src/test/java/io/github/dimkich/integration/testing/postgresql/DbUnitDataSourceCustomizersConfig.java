package io.github.dimkich.integration.testing.postgresql;

import io.github.dimkich.integration.testing.dbunit.DbUnitConfigCustomizer;
import org.dbunit.database.DatabaseConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
class DbUnitDataSourceCustomizersConfig {

    @Bean
    DbUnitConfigCustomizer dataSourceFirstCustomizer(DataSourceDbUnitCustomizerCapture capture) {
        return new FirstCustomizer(capture);
    }

    @Bean
    DbUnitConfigCustomizer dataSourceSecondCustomizer(DataSourceDbUnitCustomizerCapture capture) {
        return new SecondCustomizer(capture);
    }

    @Bean
    DbUnitConfigCustomizer dataSourceThirdCustomizer(DataSourceDbUnitCustomizerCapture capture) {
        return new ThirdCustomizer(capture);
    }

    @Bean
    DbUnitConfigCustomizer otherConnectionCustomizer() {
        return new OtherConnectionCustomizer();
    }

    @Order(10)
    static class FirstCustomizer extends ConnectionDbUnitConfigCustomizer {
        private final DataSourceDbUnitCustomizerCapture capture;

        FirstCustomizer(DataSourceDbUnitCustomizerCapture capture) {
            super("dataSource");
            this.capture = capture;
        }

        @Override
        public void customize(DatabaseConfig config) {
            capture.captureFirst(getConnectionName(), config);
            config.setProperty(DatabaseConfig.FEATURE_ALLOW_EMPTY_FIELDS, true);
            config.setProperty(DatabaseConfig.PROPERTY_BATCH_SIZE, 4321);
        }
    }

    @Order(20)
    static class SecondCustomizer extends ConnectionDbUnitConfigCustomizer {
        private final DataSourceDbUnitCustomizerCapture capture;

        SecondCustomizer(DataSourceDbUnitCustomizerCapture capture) {
            super("dataSource");
            this.capture = capture;
        }

        @Override
        public void customize(DatabaseConfig config) {
            capture.captureSecond(getConnectionName(), config);
            config.setProperty(DatabaseConfig.PROPERTY_BATCH_SIZE, 8765);
        }
    }

    @Order(30)
    static class ThirdCustomizer extends ConnectionDbUnitConfigCustomizer {
        private final DataSourceDbUnitCustomizerCapture capture;

        ThirdCustomizer(DataSourceDbUnitCustomizerCapture capture) {
            super("dataSource");
            this.capture = capture;
        }

        @Override
        public void customize(DatabaseConfig config) {
            capture.captureThird(getConnectionName(), config);
        }
    }

    static class OtherConnectionCustomizer extends ConnectionDbUnitConfigCustomizer {
        OtherConnectionCustomizer() {
            super("other");
        }

        @Override
        public void customize(DatabaseConfig config) {
            throw new AssertionError("Customizer of another connection must not be applied");
        }
    }
}
