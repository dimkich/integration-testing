package io.github.dimkich.integration.testing.dbunit;

import org.dbunit.database.DatabaseConfig;

/**
 * Programmatic customization of a DBUnit {@link DatabaseConfig}.
 * <p>
 * All beans implementing this interface are candidates for every SQL connection. Only customizers
 * whose {@link #supports(String)} returns {@code true} for the connection name are applied to that
 * connection. Customizers run after all declarative settings and are ordered with
 * {@link org.springframework.core.annotation.Order} or
 * {@link org.springframework.core.Ordered}: beans with a higher priority are applied later and can
 * override earlier ones.
 */
public interface DbUnitConfigCustomizer {

    /**
     * Whether this customizer applies to the given logical connection.
     *
     * @param connectionName logical connection name, for example {@code "dataSource"}
     * @return {@code true} to apply {@link #customize(DatabaseConfig)} to this connection
     */
    boolean supports(String connectionName);

    /**
     * Customizes the DBUnit configuration of one matched connection.
     *
     * @param config mutable DBUnit configuration to customize
     */
    void customize(DatabaseConfig config);
}
