package io.github.dimkich.integration.testing.dbunit;

import lombok.Data;
import org.dbunit.DatabaseUnitException;
import org.dbunit.database.DatabaseConfig;
import org.dbunit.database.IMetadataHandler;
import org.dbunit.database.IResultSetTableFactory;
import org.dbunit.database.statement.IStatementFactory;
import org.dbunit.dataset.datatype.IDataTypeFactory;
import org.dbunit.dataset.filter.IColumnFilter;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

/**
 * DBUnit settings of a module or connection.
 * <p>
 * The class is the shared DBUnit configuration model of SQL modules. Each module binds its own
 * module and per-connection levels and inherits them through
 * {@link io.github.dimkich.integration.testing.config.PropertyInheritanceMerger}. All nullable
 * fields represent inheritance points: a {@code null} value does not override an inherited one,
 * while maps are merged by key and {@code nullTokens} with an empty list explicitly disables
 * inherited tokens.
 * <p>
 * The settings are applied to a DBUnit {@link DatabaseConfig} by {@link #applyTo(DatabaseConfig)}.
 * The PostgreSQL module applies them after its defaults and before
 * {@link DbUnitConfigCustomizer} beans.
 * <p>
 * Notes:
 * <ul>
 *     <li>For PostgreSQL a custom {@link #datatypeFactory} must extend
 *     {@code PostgresFixtureDataTypeFactory};
 *     otherwise PostgreSQL specific types (JSON/JSONB, hstore, arrays, enums, geometry,
 *     timestamptz, timetz, bit/varbit, xml) lose their DBUnit support.</li>
 *     <li>Disabling {@link #qualifiedTableNames} for PostgreSQL breaks tables with the same name in
 *     different schemas because {@link DbUnitFixture} always passes canonical names
 *     ({@code schema.table}).</li>
 *     <li>{@link FlatXmlProperties#getCaseSensitiveTableNames()} and
 *     {@link #caseSensitiveTableNames} are configured independently. When one of them is enabled,
 *     keep the other in sync so table names in the registry and in DBUnit match.</li>
 *     <li>Keys of {@link #properties} are passed to DBUnit as is: Spring Boot does not convert
 *     kebab-case keys to camelCase for map entries. Use DBUnit short names (for example
 *     {@code allowEmptyFields}, {@code fetchSize}, {@code skipOracleRecycleBinTables}) or full
 *     DBUnit property URIs ({@code http://www.dbunit.org/...}).</li>
 * </ul>
 */
@Data
public class DbUnitProperties {

    /** Whether DBUnit accepts rows with missing columns. */
    private Boolean allowEmptyFields;

    /** Whether DBUnit executes statements in JDBC batches. */
    private Boolean batchedStatements;

    /** Whether table names in DBUnit are case-sensitive. */
    private Boolean caseSensitiveTableNames;

    /** Whether DBUnit uses schema qualified table names. */
    private Boolean qualifiedTableNames;

    /** Whether DBUnit logs a warning when a column data type is unknown. */
    private Boolean datatypeWarning;

    /** Number of rows per JDBC batch. Must be positive. */
    private Integer batchSize;

    /** JDBC fetch size for result sets. Must not be negative. */
    private Integer fetchSize;

    /** Escape pattern used by DBUnit to quote identifiers. */
    private String escapePattern;

    /** Table types used by DBUnit metadata lookup. An empty list is ignored. */
    private List<String> tableType;

    /** Fully qualified name of an {@link IDataTypeFactory} implementation with a public no-arg constructor. */
    private String datatypeFactory;

    /** Fully qualified name of an {@link IStatementFactory} implementation with a public no-arg constructor. */
    private String statementFactory;

    /** Fully qualified name of an {@link IMetadataHandler} implementation with a public no-arg constructor. */
    private String metadataHandler;

    /** Fully qualified name of an {@link IResultSetTableFactory} implementation with a public no-arg constructor. */
    private String resultSetTableFactory;

    /** Fully qualified name of an {@link IColumnFilter} implementation with a public no-arg constructor. */
    private String primaryKeyFilter;

    /**
     * Escape hatch for DBUnit properties not listed above. Keys are DBUnit short names or full
     * property URIs and are not converted from kebab-case to camelCase by Spring Boot.
     */
    private Map<String, String> properties = new LinkedHashMap<>();

    /** Settings of the flat XML reader. */
    private FlatXmlProperties flatXml;

    /** Substitutions applied to any loaded dataset. */
    private ReplacementProperties replacement;

    /**
     * Applies all non-null settings to the DBUnit configuration.
     *
     * @param config target DBUnit configuration
     * @throws IllegalArgumentException if a value or class reference is invalid
     */
    public void applyTo(DatabaseConfig config) {
        Objects.requireNonNull(config, "config");
        applyFeatures(config);
        applyProperties(config);
        applyFactories(config);
        applyAdditionalProperties(config);
    }

    private void applyFeatures(DatabaseConfig config) {
        if (allowEmptyFields != null) {
            config.setProperty(DatabaseConfig.FEATURE_ALLOW_EMPTY_FIELDS, allowEmptyFields);
        }
        if (batchedStatements != null) {
            config.setProperty(DatabaseConfig.FEATURE_BATCHED_STATEMENTS, batchedStatements);
        }
        if (caseSensitiveTableNames != null) {
            config.setProperty(DatabaseConfig.FEATURE_CASE_SENSITIVE_TABLE_NAMES, caseSensitiveTableNames);
        }
        if (qualifiedTableNames != null) {
            config.setProperty(DatabaseConfig.FEATURE_QUALIFIED_TABLE_NAMES, qualifiedTableNames);
        }
        if (datatypeWarning != null) {
            config.setProperty(DatabaseConfig.FEATURE_DATATYPE_WARNING, datatypeWarning);
        }
    }

    private void applyProperties(DatabaseConfig config) {
        if (batchSize != null) {
            if (batchSize <= 0) {
                throw new IllegalArgumentException("DBUnit batchSize must be positive: " + batchSize);
            }
            config.setProperty(DatabaseConfig.PROPERTY_BATCH_SIZE, batchSize);
        }
        if (fetchSize != null) {
            if (fetchSize < 0) {
                throw new IllegalArgumentException("DBUnit fetchSize must not be negative: " + fetchSize);
            }
            config.setProperty(DatabaseConfig.PROPERTY_FETCH_SIZE, fetchSize);
        }
        if (escapePattern != null) {
            config.setProperty(DatabaseConfig.PROPERTY_ESCAPE_PATTERN, escapePattern);
        }
        if (tableType != null && !tableType.isEmpty()) {
            config.setProperty(DatabaseConfig.PROPERTY_TABLE_TYPE, tableType.toArray(String[]::new));
        }
    }

    private void applyFactories(DatabaseConfig config) {
        if (datatypeFactory != null) {
            config.setProperty(DatabaseConfig.PROPERTY_DATATYPE_FACTORY,
                    instantiate(datatypeFactory, IDataTypeFactory.class, "datatypeFactory"));
        }
        if (statementFactory != null) {
            config.setProperty(DatabaseConfig.PROPERTY_STATEMENT_FACTORY,
                    instantiate(statementFactory, IStatementFactory.class, "statementFactory"));
        }
        if (metadataHandler != null) {
            config.setProperty(DatabaseConfig.PROPERTY_METADATA_HANDLER,
                    instantiate(metadataHandler, IMetadataHandler.class, "metadataHandler"));
        }
        if (resultSetTableFactory != null) {
            config.setProperty(DatabaseConfig.PROPERTY_RESULTSET_TABLE_FACTORY,
                    instantiate(resultSetTableFactory, IResultSetTableFactory.class, "resultSetTableFactory"));
        }
        if (primaryKeyFilter != null) {
            config.setProperty(DatabaseConfig.PROPERTY_PRIMARY_KEY_FILTER,
                    instantiate(primaryKeyFilter, IColumnFilter.class, "primaryKeyFilter"));
        }
    }

    private void applyAdditionalProperties(DatabaseConfig config) {
        if (properties == null || properties.isEmpty()) {
            return;
        }
        Properties dbUnitProperties = new Properties();
        for (Map.Entry<String, String> entry : properties.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (!StringUtils.hasText(key)) {
                throw new IllegalArgumentException("DBUnit property key must not be empty");
            }
            if (value == null) {
                throw new IllegalArgumentException("DBUnit property '" + key + "' must not have a null value");
            }
            if (DatabaseConfig.findByName(key) == null && DatabaseConfig.findByShortName(key) == null) {
                throw new IllegalArgumentException("Unknown DBUnit property '" + key + "'");
            }
            dbUnitProperties.setProperty(key, value);
        }
        try {
            config.setPropertiesByString(dbUnitProperties);
        } catch (DatabaseUnitException e) {
            throw new IllegalArgumentException("Failed to apply DBUnit properties: " + e.getMessage(), e);
        }
    }

    private static <T> T instantiate(String className, Class<T> expectedType, String propertyName) {
        if (!StringUtils.hasText(className)) {
            throw new IllegalArgumentException("DBUnit " + propertyName + " class name must not be empty");
        }
        Class<?> type;
        try {
            type = Class.forName(className);
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException("Cannot load DBUnit " + propertyName + " class '"
                    + className + "'", e);
        }
        if (!expectedType.isAssignableFrom(type)) {
            throw new IllegalArgumentException("DBUnit " + propertyName + " class '" + className
                    + "' must implement " + expectedType.getName());
        }
        try {
            return expectedType.cast(type.getDeclaredConstructor().newInstance());
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IllegalArgumentException("Cannot instantiate DBUnit " + propertyName + " class '"
                    + className + "'", e);
        }
    }

    /**
     * Settings of the DBUnit flat XML reader.
     */
    @Data
    public static class FlatXmlProperties {

        /** Column sensing mode; {@code null} keeps the default {@code true}. */
        private Boolean columnSensing;

        /** Case sensitivity of table names in the flat XML file; {@code null} keeps the DBUnit default. */
        private Boolean caseSensitiveTableNames;

        /** DTD metadata mode; {@code null} keeps the DBUnit default. */
        private Boolean dtdMetadata;
    }

    /**
     * Substitutions applied to loaded datasets.
     * <p>
     * {@link #nullTokens} is stored separately from {@link #objects} so that the YAML binder does
     * not lose entries with {@code null} values and so that an empty list can explicitly disable
     * inherited tokens.
     */
    @Data
    public static class ReplacementProperties {

        /**
         * Tokens replaced with {@code null}. {@code null} inherits the value from the parent level,
         * an empty list disables inherited tokens, and a non-empty list replaces them completely.
         */
        private List<String> nullTokens;

        /**
         * Exact value replacements (original value to replacement value).
         * <p>
         * In YAML Spring Boot treats outer square brackets as map key quoting and strips them.
         * To use a literal value such as {@code [EMPTY]} as a key, wrap the key one more time:
         * {@code "[[EMPTY]]": ""}. Keys containing other special characters require bracket
         * syntax too.
         */
        private Map<String, String> objects = new LinkedHashMap<>();

        /**
         * Substring replacements (substring to replacement substring).
         * <p>
         * In YAML wrap keys containing special characters in Spring Boot bracket notation, for
         * example {@code "[${env}]": test} produces the key {@code ${env}}; plain quoting strips
         * {@code $}, <code>{</code> and <code>}</code> while binding map keys.
         */
        private Map<String, String> substrings = new LinkedHashMap<>();

        /** Whether DBUnit fails when a value is not replaced by any mapping. */
        private Boolean strictReplacement;

        /**
         * Returns whether at least one replacement mapping is configured. A value containing only
         * {@link #strictReplacement} is treated as empty.
         *
         * @return {@code true} when no mappings are configured
         */
        public boolean isEmpty() {
            return (nullTokens == null || nullTokens.isEmpty())
                    && (objects == null || objects.isEmpty())
                    && (substrings == null || substrings.isEmpty());
        }
    }
}
