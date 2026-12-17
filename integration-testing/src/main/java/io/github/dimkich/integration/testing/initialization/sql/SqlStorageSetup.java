package io.github.dimkich.integration.testing.initialization.sql;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.dbunit.DatasetPath;
import io.github.dimkich.integration.testing.initialization.TestInit;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.List;
import java.util.Set;

/**
 * Represents a SQL storage setup configuration for integration tests.
 * This class extends {@link io.github.dimkich.integration.testing.initialization.TestInit}
 * and provides a mechanism to configure SQL storage systems by executing SQL scripts and
 * loading datasets.
 *
 * <p>SQL storage setup is typically used once per test container to configure the storage
 * with initial SQL scripts and datasets. This setup runs before individual test cases
 * and parts, allowing you to prepare the database schema and the fixture that {@code SqlStorageInit}
 * later loads. Table change actions are configured separately with
 * {@link OnTableChangeInit}.
 *
 * <p>Example XML configurations:
 * <pre>{@code
 * <!-- Basic setup with a DBUnit dataset -->
 * <init type="sqlStorageSetup" name="dataSource">
 *     <dbUnitPath>initializationData.xml</dbUnitPath>
 * </init>
 *
 * <!-- Setup with SQL file paths and explicit dataset format -->
 * <init type="sqlStorageSetup" name="dataSource">
 *     <sqlFilePath>schema.sql</sqlFilePath>
 *     <sqlFilePath>test-data.sql</sqlFilePath>
 *     <dbUnitPath format="json">initializationData.json</dbUnitPath>
 * </init>
 *
 * <!-- Setup with inline SQL statements -->
 * <init type="sqlStorageSetup" name="dataSource">
 *     <sql>CREATE TABLE IF NOT EXISTS users (id INT PRIMARY KEY, name VARCHAR(100))</sql>
 *     <sql>INSERT INTO users VALUES (1, 'John')</sql>
 *     <dbUnitPath>users.xml</dbUnitPath>
 * </init>
 *
 * <!-- Setup with SQL files and inline SQL combined -->
 * <init type="sqlStorageSetup" name="dataSource">
 *     <sqlFilePath>schema.sql</sqlFilePath>
 *     <sql>ALTER TABLE users ADD COLUMN email VARCHAR(255)</sql>
 *     <dbUnitPath>users.xml</dbUnitPath>
 * </init>
 *
 * <!-- Apply to specific test type -->
 * <init type="sqlStorageSetup" name="dataSource" applyTo="TestCase">
 *     <dbUnitPath>test-case-data.xml</dbUnitPath>
 * </init>
 * }</pre>
 *
 * @author dimkich
 * @see io.github.dimkich.integration.testing.initialization.TestInit
 * @see io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService
 */
@Getter
@Setter
@ToString
public class SqlStorageSetup extends TestInit {
    /**
     * The name of the SQL storage to configure.
     * This should match the name of a configured {@link io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService}
     * in the application context.
     * <p>
     * This is serialized as an XML attribute when using Jackson XML serialization.
     * <p>
     * XML Example:
     * <pre>{@code
     * <init type="sqlStorageSetup" name="dataSource"/>
     * }</pre>
     */
    @JacksonXmlProperty(isAttribute = true)
    private String name;

    /**
     * List of file paths to SQL scripts that should be executed during setup.
     * The paths are relative to the classpath and will be loaded as resources.
     * SQL files are executed before inline SQL statements.
     * <p>
     * XML Example:
     * <pre>{@code
     * <init type="sqlStorageSetup" name="dataSource">
     *     <sqlFilePath>schema.sql</sqlFilePath>
     *     <sqlFilePath>test-data.sql</sqlFilePath>
     * </init>
     * }</pre>
     */
    private List<String> sqlFilePath;

    /**
     * List of inline SQL statements to execute during setup.
     * These SQL statements are executed after SQL files from {@code sqlFilePath}.
     * Each element in the list represents a single SQL statement.
     * <p>
     * XML Example:
     * <pre>{@code
     * <init type="sqlStorageSetup" name="dataSource">
     *     <sql>CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(100))</sql>
     *     <sql>INSERT INTO users VALUES (1, 'John')</sql>
     * </init>
     * }</pre>
     */
    private List<String> sql;

    /**
     * Dataset paths with optional formats. The element text is a classpath path; the optional
     * {@code format} attribute names a built-in or custom format. When {@code format} is omitted,
     * {@code humanXml} is used. Elements are repeatable.
     * <p>
     * XML Example:
     * <pre>{@code
     * <init type="sqlStorageSetup" name="dataSource">
     *     <dbUnitPath>initializationData.xml</dbUnitPath>
     *     <dbUnitPath format="flatXml">flat-data.xml</dbUnitPath>
     *     <dbUnitPath format="json">db-data.json</dbUnitPath>
     *     <dbUnitPath format="csv">datasets/csv</dbUnitPath>
     * </init>
     * }</pre>
     */
    private Set<DatasetPath> dbUnitPath;
}
