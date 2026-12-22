package io.github.dimkich.integration.testing.postgresql.config;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.dbunit.DbUnitProperties;
import io.github.dimkich.integration.testing.storage.sql.table.Table;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.lang.Nullable;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuration properties for the trigger based PostgreSQL delta storage, bound from
 * {@code integration.testing.postgresql.*}.
 * <p>
 * Each entry of {@link #connections} contributes a storage whose
 * {@link io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService#getName() name}
 * is the connection key. Connection fields that are not set inherit the global settings.
 * <p>
 * DBUnit settings follow the same inheritance in this order: module
 * {@code integration.testing.postgresql.dbunit.*}, connection
 * {@code integration.testing.postgresql.connections.<name>.dbunit.*}, and finally
 * {@link io.github.dimkich.integration.testing.dbunit.DbUnitConfigCustomizer} beans that support
 * the connection. Each connection has its own configuration, fixture and database connection, so
 * settings of different connections are isolated.
 * <p>
 * A connection starts its own container by default when the test uses
 * {@link io.github.dimkich.integration.testing.postgresql.EnableTestPostgreSQL}; a
 * {@code container} block overrides the container settings or disables it, and takes precedence
 * over {@code host}. Without the block, a configured {@code host} points the connection to an
 * external database. Connections themselves must be declared explicitly; there is no implicit
 * default connection.
 */
@Data
@ConfigurationProperties(prefix = "integration.testing.postgresql", ignoreUnknownFields = false)
public class PostgresProperties {

    /** Prefix of the logical PostgreSQL connection map. */
    public static final String CONNECTIONS_PREFIX = "integration.testing.postgresql.connections";

    @Setter(onMethod_ = @Autowired)
    private PropertyInheritanceMerger merger;

    /**
     * Default PostgreSQL host for every connection.
     */
    private String host;
    /**
     * Default PostgreSQL port for every connection.
     */
    private Integer port;
    /**
     * Default database name for every connection.
     */
    private String database;
    /**
     * Default PostgreSQL user for every connection.
     */
    private String user;
    /**
     * Default PostgreSQL password for every connection.
     */
    private String password;

    /**
     * Module-wide DBUnit settings bound from {@code integration.testing.postgresql.dbunit.*} and
     * inherited by every connection.
     */
    private DbUnitProperties dbunit;

    /**
     * Per-connection settings, keyed by the resulting bean name (for example {@code dataSource}).
     */
    private Map<String, Connection> connections = new LinkedHashMap<>();

    @PostConstruct
    void init() {
        if (connections == null) {
            connections = new LinkedHashMap<>();
        }
        connections.forEach((name, connection) -> {
            ConnectionNames.validate("PostgreSQL", name);
            if (connection == null) {
                throw new IllegalStateException("PostgreSQL connection '" + name + "' must not be empty");
            }
            prepare(name, connection);
        });
    }

    private void prepare(String name, Connection connection) {
        merger.merge(connection, this);
        if (!StringUtils.hasText(connection.getDefaultSchema())) {
            connection.setDefaultSchema("public");
        }
        if (!StringUtils.hasText(connection.getHost())) {
            String hint = connection.isContainerized()
                    ? "declare the connection in the local configuration so the probe can start its container"
                    : "set " + CONNECTIONS_PREFIX + "." + name + ".host or declare a container";
            throw new IllegalStateException("PostgreSQL connection '" + name + "' has no host: " + hint);
        }
    }

    /**
     * Settings for a single PostgreSQL connection.
     */
    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Connection extends PostgresConnectionBaseProperties {
        /**
         * Schema used by {@code TableRegistry} to resolve unqualified table names. The value is
         * required and defaults to {@code public}.
         */
        private String defaultSchema = "public";
        /**
         * Number of rows DBUnit buffers before flushing a JDBC batch when loading fixtures.
         *
         * @deprecated use {@code dbunit.batch-size} instead; kept as a fallback when no DBUnit
         * batch size is configured.
         */
        @Deprecated
        private int batchSize = 10000;
        /**
         * Connection-level DBUnit settings bound from
         * {@code integration.testing.postgresql.connections.<name>.dbunit.*}. Values not set here
         * are inherited from the module DBUnit level.
         */
        private DbUnitProperties dbunit;
        /**
         * Value used by {@code ALTER SEQUENCE ... RESTART WITH} when sequences are reset around
         * test boundaries. The default {@code 1} keeps SUT generated identifiers deterministic.
         * The value must be greater than explicit fixture identifiers for the table, otherwise the
         * first generated identifier can collide with a fixture row.
         */
        private long sequenceRestartValue = 1;

        /**
         * Per-column configuration. Keys are {@code table.column} or
         * {@code schema.table.column}. In YAML the whole key must be bracket-quoted, for example
         * {@code "[public.users.metadata]"}.
         * <p>
         * A serde override is resolved by the core Serde pipeline and must define a source
         * ({@code type} or {@code bean-ref}). Columns without an override use the built-in
         * converter selected from the PostgreSQL type.
         * <p>
         * The same entry can exclude the column from the storage difference with
         * {@link PostgresColumnProperties#isIgnore()} or exclude nested value fields with
         * {@link PostgresColumnProperties#getExcludedFields()}. Primary-key columns cannot use
         * either setting, because they identify a row.
         */
        private Map<String, PostgresColumnProperties> columns = new LinkedHashMap<>();

        /**
         * Resolves per-column configuration by the canonical {@code schema.table.column} key or
         * the unqualified {@code table.column} key.
         */
        @Nullable
        public PostgresColumnProperties resolveColumn(Table table, String column) {
            if (columns == null || columns.isEmpty()) {
                return null;
            }
            PostgresColumnProperties configured = columns.get(
                    table.getCanonicalName() + "." + column);
            if (configured == null) {
                configured = columns.get(table.getUnqualified() + "." + column);
            }
            return configured;
        }
    }
}
