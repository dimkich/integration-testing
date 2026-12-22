package io.github.dimkich.integration.testing.dbunit;

import io.github.dimkich.integration.testing.IntegrationTesting;
import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.storage.sql.table.Table;
import io.github.dimkich.integration.testing.storage.sql.table.TableRegistry;
import io.github.sugarcubes.cloner.Cloner;
import org.dbunit.database.CachedResultSetTableFactory;
import org.dbunit.database.DatabaseConfig;
import org.dbunit.database.DefaultMetadataHandler;
import org.dbunit.database.statement.PreparedStatementFactory;
import org.dbunit.dataset.Column;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.DefaultDataSet;
import org.dbunit.dataset.DefaultTable;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.NoSuchColumnException;
import org.dbunit.dataset.ReplacementDataSet;
import org.dbunit.dataset.datatype.DataType;
import org.dbunit.dataset.datatype.DefaultDataTypeFactory;
import org.dbunit.dataset.filter.IColumnFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTesting
@SpringBootTest(classes = DbUnitPropertiesTest.Config.class)
class DbUnitPropertiesTest {

    @Autowired
    private Cloner cloner;

    @Test
    void emptyPropertiesDoNotOverrideConfig() {
        DatabaseConfig config = new DatabaseConfig();
        config.setProperty(DatabaseConfig.FEATURE_QUALIFIED_TABLE_NAMES, false);
        config.setProperty(DatabaseConfig.PROPERTY_BATCH_SIZE, 77);

        new DbUnitProperties().applyTo(config);

        assertThat((Boolean) config.getProperty(DatabaseConfig.FEATURE_QUALIFIED_TABLE_NAMES)).isFalse();
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE)).isEqualTo(77);
    }

    @Test
    void appliesAllTypedSettings() {
        DbUnitProperties properties = new DbUnitProperties();
        properties.setAllowEmptyFields(false);
        properties.setBatchedStatements(false);
        properties.setCaseSensitiveTableNames(true);
        properties.setQualifiedTableNames(false);
        properties.setDatatypeWarning(false);
        properties.setBatchSize(500);
        properties.setFetchSize(200);
        properties.setEscapePattern("\"?\"");
        properties.setTableType(List.of("TABLE", "VIEW"));
        properties.setDatatypeFactory(DefaultDataTypeFactory.class.getName());
        properties.setStatementFactory(PreparedStatementFactory.class.getName());
        properties.setMetadataHandler(DefaultMetadataHandler.class.getName());
        properties.setResultSetTableFactory(CachedResultSetTableFactory.class.getName());
        properties.setPrimaryKeyFilter(TestColumnFilter.class.getName());

        DatabaseConfig config = new DatabaseConfig();
        properties.applyTo(config);

        assertThat((Boolean) config.getProperty(DatabaseConfig.FEATURE_ALLOW_EMPTY_FIELDS)).isFalse();
        assertThat((Boolean) config.getProperty(DatabaseConfig.FEATURE_BATCHED_STATEMENTS)).isFalse();
        assertThat((Boolean) config.getProperty(DatabaseConfig.FEATURE_CASE_SENSITIVE_TABLE_NAMES)).isTrue();
        assertThat((Boolean) config.getProperty(DatabaseConfig.FEATURE_QUALIFIED_TABLE_NAMES)).isFalse();
        assertThat((Boolean) config.getProperty(DatabaseConfig.FEATURE_DATATYPE_WARNING)).isFalse();
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_BATCH_SIZE)).isEqualTo(500);
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_FETCH_SIZE)).isEqualTo(200);
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_ESCAPE_PATTERN)).isEqualTo("\"?\"");
        assertThat((String[]) config.getProperty(DatabaseConfig.PROPERTY_TABLE_TYPE))
                .containsExactly("TABLE", "VIEW");
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_DATATYPE_FACTORY))
                .isInstanceOf(DefaultDataTypeFactory.class);
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_STATEMENT_FACTORY))
                .isInstanceOf(PreparedStatementFactory.class);
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_METADATA_HANDLER))
                .isInstanceOf(DefaultMetadataHandler.class);
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_RESULTSET_TABLE_FACTORY))
                .isInstanceOf(CachedResultSetTableFactory.class);
        assertThat(config.getProperty(DatabaseConfig.PROPERTY_PRIMARY_KEY_FILTER))
                .isInstanceOf(TestColumnFilter.class);
    }

    @Test
    void ignoresEmptyTableType() {
        DbUnitProperties properties = new DbUnitProperties();
        properties.setTableType(List.of());

        DatabaseConfig config = new DatabaseConfig();
        properties.applyTo(config);

        assertThat((String[]) config.getProperty(DatabaseConfig.PROPERTY_TABLE_TYPE))
                .containsExactly("TABLE");
    }

    @Test
    @SuppressWarnings("HttpUrlsUsage")
    void additionalPropertiesAppliedAfterTypedSettings() {
        DbUnitProperties properties = new DbUnitProperties();
        properties.setFetchSize(100);
        properties.getProperties().put("fetchSize", "321");
        properties.getProperties().put(
                "http://www.dbunit.org/features/skipOracleRecycleBinTables", "true");

        DatabaseConfig config = new DatabaseConfig();
        properties.applyTo(config);

        assertThat(config.getProperty(DatabaseConfig.PROPERTY_FETCH_SIZE)).isEqualTo(321);
        assertThat((Boolean) config.getProperty(DatabaseConfig.FEATURE_SKIP_ORACLE_RECYCLEBIN_TABLES)).isTrue();
    }

    @Test
    void rejectsInvalidValues() {
        DbUnitProperties batchSize = new DbUnitProperties();
        batchSize.setBatchSize(0);
        assertThatThrownBy(() -> batchSize.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class);

        DbUnitProperties negativeBatchSize = new DbUnitProperties();
        negativeBatchSize.setBatchSize(-1);
        assertThatThrownBy(() -> negativeBatchSize.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class);

        DbUnitProperties fetchSize = new DbUnitProperties();
        fetchSize.setFetchSize(-1);
        assertThatThrownBy(() -> fetchSize.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidFactoryReferences() {
        DbUnitProperties missingClass = new DbUnitProperties();
        missingClass.setDatatypeFactory("com.example.MissingDataTypeFactory");
        assertThatThrownBy(() -> missingClass.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasRootCauseInstanceOf(ClassNotFoundException.class);

        DbUnitProperties incompatibleClass = new DbUnitProperties();
        incompatibleClass.setDatatypeFactory(String.class.getName());
        assertThatThrownBy(() -> incompatibleClass.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("datatypeFactory")
                .hasMessageContaining(String.class.getName())
                .hasMessageContaining("IDataTypeFactory");

        DbUnitProperties noDefaultConstructor = new DbUnitProperties();
        noDefaultConstructor.setDatatypeFactory(NoDefaultConstructorDataTypeFactory.class.getName());
        assertThatThrownBy(() -> noDefaultConstructor.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasRootCauseInstanceOf(NoSuchMethodException.class);
    }

    @Test
    void rejectsInvalidAdditionalProperties() {
        DbUnitProperties emptyKey = new DbUnitProperties();
        emptyKey.getProperties().put("", "value");
        assertThatThrownBy(() -> emptyKey.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class);

        DbUnitProperties nullValue = new DbUnitProperties();
        nullValue.getProperties().put("fetchSize", null);
        assertThatThrownBy(() -> nullValue.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class);

        DbUnitProperties unknownKey = new DbUnitProperties();
        unknownKey.getProperties().put("notARealDbUnitProperty", "true");
        assertThatThrownBy(() -> unknownKey.applyTo(new DatabaseConfig()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("notARealDbUnitProperty");
    }

    @Test
    void mergerMergesModuleAndConnectionLevels() {
        DbUnitProperties module = new DbUnitProperties();
        module.setBatchSize(200);
        module.setTableType(List.of("TABLE", "VIEW"));
        module.getProperties().put("fetchSize", "200");
        module.getProperties().put("batchSize", "300");
        module.setReplacement(new DbUnitProperties.ReplacementProperties());
        module.getReplacement().setNullTokens(List.of("[NULL]"));
        module.getReplacement().getObjects().put("A", "module");
        module.getReplacement().getObjects().put("B", "module");
        module.getReplacement().getSubstrings().put("${env}", "module");

        DbUnitProperties connection = new DbUnitProperties();
        connection.getProperties().put("fetchSize", "400");
        connection.setReplacement(new DbUnitProperties.ReplacementProperties());
        connection.getReplacement().setNullTokens(List.of());
        connection.getReplacement().getObjects().put("C", "connection");

        PropertyInheritanceMerger merger = new PropertyInheritanceMerger(cloner);
        merger.merge(connection, module);

        assertThat(connection.getBatchSize()).isEqualTo(200);
        assertThat(connection.getTableType()).containsExactly("TABLE", "VIEW");
        assertThat(connection.getProperties())
                .containsEntry("fetchSize", "400")
                .containsEntry("batchSize", "300");
        assertThat(connection.getReplacement().getNullTokens()).isEmpty();
        assertThat(connection.getReplacement().getObjects())
                .containsEntry("A", "module")
                .containsEntry("B", "module")
                .containsEntry("C", "connection");
        assertThat(connection.getReplacement().getSubstrings()).containsEntry("${env}", "module");
    }

    @Test
    void flatXmlReaderAppliesOptionValues() throws Exception {
        FlatXmlDatasetReader reader = new FlatXmlDatasetReader();

        IDataSet defaults = reader.read(resource("""
                <dataset>
                    <users id="1" name="Alice"/>
                    <users id="2" name="Bob" email="bob@test.com"/>
                </dataset>
                """));
        assertThat(defaults.getTable("users").getValue(1, "email")).isEqualTo("bob@test.com");

        DbUnitProperties.FlatXmlProperties noColumnSensing = new DbUnitProperties.FlatXmlProperties();
        noColumnSensing.setColumnSensing(false);
        IDataSet withoutSensing = reader.read(resource("""
                <dataset>
                    <users id="1" name="Alice"/>
                    <users id="2" name="Bob" email="bob@test.com"/>
                </dataset>
                """), noColumnSensing);
        assertThatThrownBy(() -> withoutSensing.getTable("users").getValue(1, "email"))
                .isInstanceOf(NoSuchColumnException.class);
    }

    @Test
    void flatXmlReaderAppliesCaseSensitivityAndDtdMetadata() throws Exception {
        FlatXmlDatasetReader reader = new FlatXmlDatasetReader();
        String caseXml = """
                <dataset>
                    <Users id="1"/>
                    <users id="2"/>
                </dataset>
                """;

        IDataSet caseInsensitive = reader.read(resource(caseXml));
        assertThat(caseInsensitive.getTableNames()).containsExactly("Users");
        assertThat(caseInsensitive.getTable("Users").getRowCount()).isEqualTo(2);

        DbUnitProperties.FlatXmlProperties caseSensitive = new DbUnitProperties.FlatXmlProperties();
        caseSensitive.setCaseSensitiveTableNames(true);
        IDataSet sensitive = reader.read(resource(caseXml), caseSensitive);
        assertThat(sensitive.getTableNames()).containsExactly("Users", "users");

        String dtdXml = """
                <!DOCTYPE dataset [
                  <!ELEMENT dataset ANY>
                  <!ELEMENT users EMPTY>
                  <!ATTLIST users id CDATA #REQUIRED email CDATA #IMPLIED>
                ]>
                <dataset>
                    <users id="1"/>
                </dataset>
                """;
        DbUnitProperties.FlatXmlProperties withDtd = new DbUnitProperties.FlatXmlProperties();
        withDtd.setDtdMetadata(true);
        IDataSet dtdEnabled = reader.read(resource(dtdXml), withDtd);
        assertThat(dtdEnabled.getTable("users").getValue(0, "email")).isNull();

        DbUnitProperties.FlatXmlProperties withoutDtd = new DbUnitProperties.FlatXmlProperties();
        withoutDtd.setDtdMetadata(false);
        IDataSet dtdDisabled = reader.read(resource(dtdXml), withoutDtd);
        assertThatThrownBy(() -> dtdDisabled.getTable("users").getValue(0, "email"))
                .isInstanceOf(NoSuchColumnException.class);
    }

    @Test
    void loaderAppliesExplicitPropertiesOnly() throws Exception {
        DatasetLoader loader = new DatasetLoader(List.of());
        DatasetPath dataset = DatasetPath.of("dbunit/flat-settings.xml", "flatXml");

        IDataSet withoutProperties = loader.read(dataset);
        assertThat(withoutProperties.getTable("users").getValue(1, "email"))
                .isEqualTo("bob@test.com");

        DbUnitProperties properties = new DbUnitProperties();
        properties.setFlatXml(new DbUnitProperties.FlatXmlProperties());
        properties.getFlatXml().setColumnSensing(false);
        IDataSet withProperties = loader.read(dataset, properties);
        assertThatThrownBy(() -> withProperties.getTable("users").getValue(1, "email"))
                .isInstanceOf(NoSuchColumnException.class);
    }

    @Test
    void loaderAppliesReplacementToCustomReaderAndRespectsPriority() throws Exception {
        DatasetReader customReader = customReader();
        DatasetLoader loader = new DatasetLoader(List.of(customReader));
        DbUnitProperties properties = replacementProperties();
        properties.getReplacement().getObjects().put("[NULL]", "from-objects");

        IDataSet dataSet = loader.read(DatasetPath.of("unused", "custom"), properties);

        assertThat(dataSet).isInstanceOf(ReplacementDataSet.class);
        assertThat(dataSet.getTable("users").getValue(0, "name")).isNull();
        assertThat(dataSet.getTable("users").getValue(0, "object")).isEqualTo("");
        assertThat(dataSet.getTable("users").getValue(0, "text")).isEqualTo("prefix-test-suffix");
    }

    @Test
    void loaderAppliesReplacementToBuiltInFlatXmlReader() throws Exception {
        DatasetLoader loader = new DatasetLoader(List.of());
        DbUnitProperties properties = replacementProperties();

        IDataSet dataSet = loader.read(DatasetPath.of("dbunit/replacement-flat.xml", "flatXml"),
                properties);

        assertThat(dataSet).isInstanceOf(ReplacementDataSet.class);
        assertThat(dataSet.getTable("users").getValue(0, "name")).isNull();
        assertThat(dataSet.getTable("users").getValue(0, "email")).isEqualTo("");
        assertThat(dataSet.getTable("users").getValue(0, "note")).isEqualTo("prefix-test-suffix");
    }

    @Test
    void loaderDoesNotWrapWhenReplacementHasOnlyStrictFlag() throws Exception {
        DatasetLoader loader = new DatasetLoader(List.of(customReader()));
        DbUnitProperties properties = new DbUnitProperties();
        properties.setReplacement(new DbUnitProperties.ReplacementProperties());
        properties.getReplacement().setStrictReplacement(true);

        IDataSet dataSet = loader.read(DatasetPath.of("unused", "custom"), properties);

        assertThat(dataSet).isNotInstanceOf(ReplacementDataSet.class);
    }

    @Test
    void fixtureAppliesItsProperties() throws Exception {
        DatasetLoader loader = new DatasetLoader(List.of());
        TableRegistry registry = new TableRegistry("public");
        DbUnitProperties fixtureProperties = new DbUnitProperties();
        fixtureProperties.setReplacement(new DbUnitProperties.ReplacementProperties());
        fixtureProperties.getReplacement().setNullTokens(List.of("[NULL]"));
        fixtureProperties.getReplacement().getSubstrings().put("${env}", "fixture");
        DbUnitFixture fixture = new DbUnitFixture(registry, loader, fixtureProperties);

        fixture.setDatasets(List.of(DatasetPath.of("dbunit/replacement-flat.xml", "flatXml")));

        Table users = registry.resolve("users");
        assertThat(fixture.isConfigured()).isTrue();
        assertThat(fixture.getTables()).containsExactly(users);
        assertThat(fixture.getRowCount(users)).isEqualTo(1);
        IDataSet filtered = fixture.filteredDataSet(fixture.getTables());
        assertThat(filtered.getTable("public.users").getValue(0, "name")).isNull();
        assertThat(filtered.getTable("public.users").getValue(0, "email")).isEqualTo("[EMPTY]");
        assertThat(filtered.getTable("public.users").getValue(0, "note"))
                .isEqualTo("prefix-fixture-suffix");
    }

    private static DbUnitProperties replacementProperties() {
        DbUnitProperties properties = new DbUnitProperties();
        properties.setReplacement(new DbUnitProperties.ReplacementProperties());
        properties.getReplacement().setNullTokens(List.of("[NULL]"));
        properties.getReplacement().getObjects().put("[EMPTY]", "");
        properties.getReplacement().getSubstrings().put("${env}", "test");
        properties.getReplacement().setStrictReplacement(false);
        return properties;
    }

    private static DatasetReader customReader() {
        return new DatasetReader() {
            @Override
            public String getFormat() {
                return "custom";
            }

            @Override
            public IDataSet read(Resource resource) throws DataSetException {
                DefaultTable table = new DefaultTable("users", new Column[]{
                        new Column("id", DataType.INTEGER),
                        new Column("name", DataType.VARCHAR),
                        new Column("object", DataType.VARCHAR),
                        new Column("text", DataType.VARCHAR)});
                table.addRow(new Object[]{1, "[NULL]", "[EMPTY]", "prefix-${env}-suffix"});
                DefaultDataSet dataSet = new DefaultDataSet();
                dataSet.addTable(table);
                return dataSet;
            }
        };
    }

    private static Resource resource(String content) {
        return new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8));
    }

    public static class TestColumnFilter implements IColumnFilter {
        @Override
        public boolean accept(String tableName, Column column) {
            return true;
        }
    }

    public static class NoDefaultConstructorDataTypeFactory extends DefaultDataTypeFactory {
        public NoDefaultConstructorDataTypeFactory(String marker) {
        }
    }

    @Configuration
    static class Config {
    }
}
