package io.github.dimkich.integration.testing.postgresql;

import io.github.dimkich.integration.testing.postgresql.dbunit.PostgresFixtureDataTypeFactory;

/**
 * Test data type factory used to verify that the configured PostgreSQL data type factory is
 * instantiated and applied. Extending {@link PostgresFixtureDataTypeFactory} keeps support for
 * PostgreSQL specific types such as JSONB.
 */
public class CustomPostgresFixtureDataTypeFactory extends PostgresFixtureDataTypeFactory {
}
