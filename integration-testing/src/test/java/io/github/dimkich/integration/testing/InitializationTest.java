package io.github.dimkich.integration.testing;

import io.github.dimkich.integration.testing.date.time.DateTimeService;
import io.github.dimkich.integration.testing.date.time.MockJavaTime;
import io.github.dimkich.integration.testing.date.time.PeriodDuration;
import io.github.dimkich.integration.testing.dbunit.DatasetLoader;
import io.github.dimkich.integration.testing.dbunit.DatasetReader;
import io.github.dimkich.integration.testing.dbunit.DbUnitFixture;
import io.github.dimkich.integration.testing.execution.StubBean;
import io.github.dimkich.integration.testing.initialization.InitializationService;
import io.github.dimkich.integration.testing.serde.binary.BinaryByteOrder;
import io.github.dimkich.integration.testing.serde.binary.BinaryDataType;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import io.github.dimkich.integration.testing.storage.sql.SQLDataStorage;
import io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService;
import io.github.dimkich.integration.testing.storage.sql.SequenceResetScheduler;
import io.github.dimkich.integration.testing.storage.sql.StorageChanges;
import io.github.dimkich.integration.testing.storage.sql.StorageStateFactory;
import io.github.dimkich.integration.testing.storage.sql.StorageTransitionExecutor;
import io.github.dimkich.integration.testing.storage.sql.TableRevisionTracker;
import io.github.dimkich.integration.testing.storage.sql.state.ExactMutationImpact;
import io.github.dimkich.integration.testing.storage.sql.state.MutationImpact;
import io.github.dimkich.integration.testing.storage.sql.state.StorageMutation;
import io.github.dimkich.integration.testing.storage.sql.state.TransitionAnalyzer;
import io.github.dimkich.integration.testing.storage.sql.table.Table;
import io.github.dimkich.integration.testing.storage.sql.table.TableName;
import io.github.dimkich.integration.testing.storage.sql.table.TableRegistry;
import io.github.dimkich.integration.testing.storage.sql.table.TableSet;
import lombok.Cleanup;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.dbunit.dataset.Column;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.DefaultDataSet;
import org.dbunit.dataset.DefaultTable;
import org.dbunit.dataset.DefaultTableMetaData;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.ITable;
import org.dbunit.dataset.datatype.DataType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MockJavaTime
@SpringBootTest(classes = InitializationTest.Config.class)
@StubBean(stubClass = InitializationTest.StubProbe.class)
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@TestMethodOrder(MethodOrderer.MethodName.class)
public class InitializationTest {
    private final DynamicTestBuilder dynamicTestBuilder;
    private final TestDataStorages testDataStorages;

    private static Locale originalDefaultLocale;
    private static Locale originalDisplayLocale;
    private static Locale originalFormatLocale;

    @BeforeAll
    static void setUp() {
        originalDefaultLocale = Locale.getDefault();
        originalDisplayLocale = Locale.getDefault(Locale.Category.DISPLAY);
        originalFormatLocale = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.UK);
    }

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("initialization.xml");
    }

    @Test
    void zzRootRestoresTableChangeActions() {
        for (SQLDataStorageService storage : testDataStorages
                .getTestDataStorages(SQLDataStorageService.class).toList()) {
            assertTrue(storage.getTableChangeActions().isEmpty(),
                    "Table-change actions must be cleared after the root test: " + storage.getName());
        }
    }

    @AfterAll
    static void tearDown() {
        try {
            assertEquals(Locale.UK, Locale.getDefault(),
                    "LocaleInit declared in the root container must be restored after the test tree");
            assertEquals(Locale.UK, Locale.getDefault(Locale.Category.DISPLAY),
                    "LocaleInit declared in the root container must be restored after the test tree");
            assertEquals(Locale.UK, Locale.getDefault(Locale.Category.FORMAT),
                    "LocaleInit declared in the root container must be restored after the test tree");
        } finally {
            Locale.setDefault(originalDefaultLocale);
            if (!originalFormatLocale.equals(originalDefaultLocale)) {
                Locale.setDefault(Locale.Category.FORMAT, originalFormatLocale);
            }
            if (!originalDisplayLocale.equals(originalDefaultLocale)) {
                Locale.setDefault(Locale.Category.DISPLAY, originalDisplayLocale);
            }
        }
    }

    @Configuration
    static class Config {
        @Bean
        DateTime dateTime() {
            return new DateTime();
        }

        @Bean
        DateTimeMutator dateTimeMutator(DateTimeService dateTimeService) {
            return new DateTimeMutator(dateTimeService);
        }

        @Bean
        Bean1 bean1() {
            return new Bean1();
        }

        @Bean
        Bean2 bean2() {
            return new Bean2();
        }

        @Bean
        BeanCount beanCount() {
            return new BeanCount(bean1(), bean2());
        }

        @Bean
        StubProbe stubProbe() {
            return new StubProbe();
        }

        @Bean
        HookProbe hookProbe(@Qualifier("fieldAccessBean") FieldAccessBean fieldAccessBean,
                            StubProbe stubProbe,
                            @Qualifier("testSQLDataStorage") TestSQLDataStorage testSQLDataStorage) {
            return new HookProbe(fieldAccessBean, stubProbe, testSQLDataStorage);
        }

        @Bean
        LocaleProbe localeProbe() {
            return new LocaleProbe();
        }

        @Bean
        TableRegistry tableRegistry() {
            return new TableRegistry("public");
        }

        @Bean
        TestSQLDataStorage testSQLDataStorage(TableRegistry tableRegistry) {
            return new TestSQLDataStorage("dataSource", tableRegistry);
        }

        @Bean
        SequenceTestSQLDataStorage secondarySQLDataStorage(TableRegistry tableRegistry) {
            return new SequenceTestSQLDataStorage("secondaryDataSource", tableRegistry);
        }

        @Bean
        SQLDataStorageService sqlDataStorageService(@Lazy InitializationService initializationService,
                                                    TableRegistry tableRegistry,
                                                    @Qualifier("testSQLDataStorage")
                                                    TestSQLDataStorage testSQLDataStorage,
                                                    DatasetLoader datasetLoader) {
            return createStorageService(initializationService, tableRegistry, testSQLDataStorage, datasetLoader);
        }

        @Bean
        SQLDataStorageService secondarySQLDataStorageService(@Lazy InitializationService initializationService,
                                                             TableRegistry tableRegistry,
                                                             @Qualifier("secondarySQLDataStorage")
                                                             SequenceTestSQLDataStorage secondarySQLDataStorage,
                                                             DatasetLoader datasetLoader) {
            return createStorageService(initializationService, tableRegistry, secondarySQLDataStorage, datasetLoader);
        }

        @Bean
        ClearTablesFacade clearTablesFacade(@Qualifier("sqlDataStorageService")
                                            SQLDataStorageService sqlDataStorageService,
                                            @Qualifier("testSQLDataStorage")
                                            TestSQLDataStorage testSQLDataStorage) {
            return new ClearTablesFacade(sqlDataStorageService, testSQLDataStorage);
        }

        @Bean
        StorageOperationsFacade storageOperationsFacade(@Qualifier("testSQLDataStorage")
                                                        TestSQLDataStorage testSQLDataStorage,
                                                        @Qualifier("secondarySQLDataStorage")
                                                        SequenceTestSQLDataStorage secondarySQLDataStorage) {
            return new StorageOperationsFacade(testSQLDataStorage, secondarySQLDataStorage);
        }

        @Bean
        ProxyReloadFacade proxyReloadFacade(ReloadTarget reloadTarget,
                                            @Qualifier("testSQLDataStorage")
                                            TestSQLDataStorage testSQLDataStorage) {
            return new ProxyReloadFacade(reloadTarget, testSQLDataStorage);
        }

        @Bean
        ReloadTarget reloadTarget() {
            return new ReloadTarget();
        }

        @Bean
        Marker reloadProxy(ReloadTarget reloadTarget) {
            ProxyFactory factory = new ProxyFactory(reloadTarget);
            factory.addInterface(Marker.class);
            factory.setProxyTargetClass(false);
            return (Marker) factory.getProxy();
        }

        @Bean
        FieldAccessBean fieldAccessBean() {
            return new FieldAccessBean();
        }

        @Bean
        PropertyAccessBean propertyAccessBean() {
            return new PropertyAccessBean();
        }

        @Bean
        PropertyAccessBean proxiedPropertyAccessBean() {
            ProxyFactory factory = new ProxyFactory(new PropertyAccessBean());
            factory.setProxyTargetClass(true);
            return (PropertyAccessBean) factory.getProxy();
        }

        @Bean
        FieldAccessProbe fieldAccessProbe(FieldAccessBean fieldAccessBean) {
            return new FieldAccessProbe(fieldAccessBean);
        }

        @Bean
        PropertyAccessProbe propertyAccessProbe(@Qualifier("propertyAccessBean") PropertyAccessBean propertyAccessBean,
                                                @Qualifier("proxiedPropertyAccessBean") PropertyAccessBean proxiedPropertyAccessBean) {
            return new PropertyAccessProbe(propertyAccessBean, proxiedPropertyAccessBean);
        }

        @Bean
        SetterBean setterBean() {
            return new SetterBean();
        }

        @Bean
        SetterProbe setterProbe(SetterBean setterBean) {
            return new SetterProbe(setterBean);
        }

        private static SQLDataStorageService createStorageService(
                InitializationService initializationService,
                TableRegistry tableRegistry,
                TestSQLDataStorage storage,
                DatasetLoader datasetLoader) {
            DbUnitFixture fixture = new DbUnitFixture(tableRegistry, datasetLoader);
            return new SQLDataStorageService(
                    storage,
                    initializationService,
                    tableRegistry,
                    fixture,
                    new StorageStateFactory(tableRegistry, fixture),
                    new StorageTransitionExecutor(storage, fixture),
                    new TableRevisionTracker(),
                    new SequenceResetScheduler(storage),
                    new TransitionAnalyzer(tableRegistry));
        }

        @Bean
        DatasetReader customDatasetReader() {
            return new CustomDatasetReader("custom");
        }

        @Bean
        TestConverter converter() {
            return t -> {
                if (!t.isContainer()) {
                    Object result = t.getResult();
                    if (result instanceof ZonedDateTime dateTime) {
                        // Jackson 2.14 keeps ZoneRegion("UTC"), 2.15+ uses ZoneOffset.UTC,
                        // and toString() renders them differently. The zone id is irrelevant
                        // for these tests, so normalize it to keep names stable.
                        t.setName(dateTime.withZoneSameInstant(ZoneId.of("UTC")).toString());
                    } else {
                        t.setName(String.valueOf(result));
                    }
                }
            };
        }
    }

    @Getter
    @RequiredArgsConstructor
    public static class CustomDatasetReader implements DatasetReader {
        private final String format;

        @Override
        public IDataSet read(Resource resource) throws DataSetException, IOException {
            @Cleanup InputStream input = resource.getInputStream();
            String line = new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
            String[] parts = line.split("\\|");
            if (parts.length < 2) {
                throw new DataSetException("Expected '<table>|<column>=<value>|...' in custom dataset");
            }
            String tableName = parts[0];
            List<Column> columns = new ArrayList<>();
            List<Object> values = new ArrayList<>();
            for (int i = 1; i < parts.length; i++) {
                int separator = parts[i].indexOf('=');
                if (separator <= 0) {
                    throw new DataSetException("Expected 'column=value' in custom dataset: " + parts[i]);
                }
                columns.add(new Column(parts[i].substring(0, separator), DataType.UNKNOWN));
                values.add(parts[i].substring(separator + 1));
            }
            DefaultTable table = new DefaultTable(new DefaultTableMetaData(tableName, columns.toArray(Column[]::new)));
            table.addRow(values.toArray());
            DefaultDataSet dataSet = new DefaultDataSet();
            dataSet.addTable(table);
            return dataSet;
        }
    }

    public static class DateTime {
        public ZonedDateTime getDateTime() {
            return ZonedDateTime.now();
        }
    }

    @RequiredArgsConstructor
    public static class DateTimeMutator {
        private final DateTimeService dateTimeService;

        public ZonedDateTime shiftOneDay() {
            ZonedDateTime shifted = dateTimeService.getDateTime().plusDays(1);
            dateTimeService.setNow(shifted);
            return shifted;
        }
    }

    @RequiredArgsConstructor
    public static class BeanCount {
        private final Bean1 bean1;
        private final Bean2 bean2;

        public Map<String, Integer> count() {
            Map<String, Integer> map = new LinkedHashMap<>();
            map.put("bean1", bean1.count());
            map.put("bean2", bean2.count());
            return map;
        }
    }

    public static class Bean1 {
        private int count;
        private String lastArgs;

        public void init() {
            count++;
        }

        public void initWithArgs(String text, Integer number) {
            lastArgs = text + ":" + number;
        }

        public String lastArgs() {
            return lastArgs;
        }

        public int count() {
            int c = count;
            count = 0;
            return c;
        }
    }

    public static class Bean2 {
        private int count;

        public void init() {
            count++;
        }

        public int count() {
            int c = count;
            count = 0;
            return c;
        }
    }

    public static class StubProbe {
        private int calls;

        public String next() {
            calls++;
            return "real " + calls;
        }
    }

    @RequiredArgsConstructor
    public static class HookProbe {
        private final FieldAccessBean fieldAccessBean;
        private final StubProbe stubProbe;
        private final TestSQLDataStorage testSQLDataStorage;
        private final List<String> events = new ArrayList<>();

        public void record(String event) {
            events.add(event);
        }

        public void recordFieldText() {
            events.add("text=" + fieldAccessBean.text);
        }

        public void recordDefaultLocale() {
            events.add("locale=" + Locale.getDefault());
        }

        public void recordStub() {
            String value = stubProbe.next();
            events.add(value.startsWith("stubbed") ? "stubbed" : "real");
        }

        public void recordStorageOperations() {
            List<String> operations = new ArrayList<>(testSQLDataStorage.operations());
            events.add(operations.contains("Load t1") ? "storage=Load t1" : "storage=" + operations);
        }

        public String events() {
            String result = String.join(",", events);
            events.clear();
            return result;
        }

        public String eventsOrNone() {
            return events.isEmpty() ? "none" : events();
        }

        public void clear() {
            events.clear();
        }
    }

    public static class LocaleProbe {
        public String defaultLocale() {
            return Locale.getDefault().toString();
        }

        public String displayLocale() {
            return Locale.getDefault(Locale.Category.DISPLAY).toString();
        }

        public String isRootLocale() {
            return String.valueOf(Locale.getDefault().equals(Locale.ROOT));
        }

        public String parseBinarySettings() {
            return BinaryByteOrder.fromString("little_endian") + ","
                    + BinaryDataType.fromString("int");
        }
    }

    @RequiredArgsConstructor
    public static class ClearTablesFacade {
        private final SQLDataStorageService storage;
        private final TestSQLDataStorage testStorage;

        public List<String> clearT1() throws Exception {
            storage.clearTables(List.of("t1"));
            return testStorage.operations();
        }
    }

    @RequiredArgsConstructor
    public static class StorageOperationsFacade {
        private final TestSQLDataStorage testStorage;
        private final SequenceTestSQLDataStorage secondaryStorage;

        public List<String> operations() {
            List<String> result = new ArrayList<>();
            result.addAll(testStorage.operations());
            result.addAll(secondaryStorage.operations());
            return result;
        }
    }

    @RequiredArgsConstructor
    public static class ProxyReloadFacade {
        private final ReloadTarget reloadTarget;
        private final TestSQLDataStorage testStorage;

        public List<String> reloadAndOperations() {
            List<String> result = new ArrayList<>();
            result.add(String.valueOf(reloadTarget.count()));
            result.addAll(testStorage.operations());
            return result;
        }
    }

    public interface Marker {
    }

    public static class ReloadTarget {
        private int count;

        public void reload() {
            count++;
        }

        public int count() {
            return count;
        }
    }

    @RequiredArgsConstructor
    public static class TestSQLDataStorage implements SQLDataStorage {
        @Getter
        private final String name;
        private final TableRegistry registry;
        private final List<String> operations = new ArrayList<>();
        private final Map<String, String> pendingTags = new LinkedHashMap<>();
        private final Map<String, Map<TableName, List<String>>> pendingRevertByTag = new LinkedHashMap<>();
        private final Map<TableName, List<String>> pendingSut = new LinkedHashMap<>();
        private final List<String> loadedFixture = new ArrayList<>();
        private long tagSequence;

        @Override
        public StorageChanges getStorageChanges(String postReadSql) {
            List<StorageMutation> mutations = new ArrayList<>();
            for (Map.Entry<TableName, List<String>> entry : pendingSut.entrySet()) {
                StorageMutation mutation = StorageMutation.builder(registry)
                        .impact(registry.resolve(entry.getKey()), MutationImpact.revertible(1,
                                () -> new ExactMutationImpact(1, entry.getValue())))
                        .build();
                mutations.add(mutation);
            }
            mutations.addAll(buildAppliedSqlMutations(registry));
            pendingSut.clear();
            if (postReadSql != null && !postReadSql.isBlank()) {
                executeSql(List.of(postReadSql), List.of());
            }
            return StorageChanges.of(() -> null, () -> mutations);
        }

        private List<StorageMutation> buildAppliedSqlMutations(TableRegistry registry) {
            List<StorageMutation> appliedSqlMutations = new ArrayList<>(pendingTags.size());
            for (Map.Entry<String, String> tagEntry : pendingTags.entrySet()) {
                StorageMutation.StorageMutationBuilder builder = StorageMutation.builder(registry)
                        .script(tagEntry.getValue());
                Map<TableName, List<String>> revertByTable = pendingRevertByTag.get(tagEntry.getKey());
                if (revertByTable != null) {
                    for (Map.Entry<TableName, List<String>> tableEntry : revertByTable.entrySet()) {
                        builder.impact(registry.resolve(tableEntry.getKey()),
                                MutationImpact.revertible(1,
                                        () -> new ExactMutationImpact(1, tableEntry.getValue())));
                    }
                }
                appliedSqlMutations.add(builder.build());
            }
            pendingTags.clear();
            pendingRevertByTag.clear();
            return appliedSqlMutations;
        }

        @Override
        public void executeSql(Collection<String> untrackedSql, Collection<String> trackedSql) {
            operations.addAll(untrackedSql);
            Map<String, String> taggedSql = new LinkedHashMap<>();
            for (String statement : trackedSql) {
                String tag = "n" + tagSequence++;
                taggedSql.put(tag, statement);
                operations.add(statement);
                Set<TableName> tables = new LinkedHashSet<>();
                for (TableName table : getTables()) {
                    if (statement.matches(".*\\b" + table.getUnqualified() + "\\b.*")) {
                        tables.add(table);
                    }
                }
                if (!tables.isEmpty()) {
                    Map<TableName, List<String>> byTable = new LinkedHashMap<>();
                    for (TableName table : tables) {
                        byTable.put(table, List.of("revert " + table.getUnqualified()));
                    }
                    pendingRevertByTag.put(tag, byTable);
                }
            }
            pendingTags.putAll(taggedSql);
        }

        public List<String> operations() {
            List<String> result = new ArrayList<>(operations);
            operations.clear();
            return result;
        }

        public void reloadT1() {
            operations.add("reloaded t1");
        }

        /**
         * Simulates a SUT mutation: data changed by the application outside an init. Returns and clears
         * the accumulated operations so that the expectations of the following tests are not mixed
         * with the current ones.
         */
        public List<String> sutMutationT1() {
            pendingSut.put(TableName.unqualified("t1"), List.of("revert t1"));
            return operations();
        }

        @Override
        public void loadFixture(DbUnitFixture fixture, TableSet tables) {
            loadedFixture.clear();
            for (Table table : tables) {
                operations.add("Load " + table.getUnqualified());
            }
            try {
                IDataSet dataSet = fixture.filteredDataSet(tables);
                for (String tableName : dataSet.getTableNames()) {
                    ITable table = dataSet.getTable(tableName);
                    Column[] columns = table.getTableMetaData().getColumns();
                    for (int row = 0; row < table.getRowCount(); row++) {
                        StringBuilder line = new StringBuilder(tableName).append(':');
                        for (Column column : columns) {
                            Object value = table.getValue(row, column.getColumnName());
                            line.append(' ').append(column.getColumnName()).append('=')
                                    .append(value == null ? "<null>" : value);
                        }
                        loadedFixture.add(line.toString());
                    }
                }
            } catch (DataSetException e) {
                throw new IllegalStateException(e);
            }
        }

        public List<String> loadedFixture() {
            List<String> result = new ArrayList<>(loadedFixture);
            result.sort(Comparator.naturalOrder());
            loadedFixture.clear();
            return result;
        }

        @Override
        public void initialize() {
            reset();
            registry.updateTables(getTables());
        }

        private Set<TableName> getTables() {
            return new LinkedHashSet<>(List.of(
                    TableName.unqualified("t1"),
                    TableName.unqualified("t2"),
                    TableName.unqualified("t3"),
                    TableName.unqualified("t4"),
                    TableName.unqualified("t5"),
                    TableName.unqualified("t6"),
                    TableName.unqualified("t7"),
                    TableName.unqualified("t8"),
                    TableName.unqualified("t9")));
        }

        @Override
        public String getClearSql(TableSet tables) {
            List<String> names = new ArrayList<>();
            for (Table table : tables) {
                names.add(table.getUnqualified());
            }
            return "clear " + names;
        }

        @Override
        public String getSequenceRestartSql() {
            return "";
        }

        private void reset() {
            pendingTags.clear();
            pendingRevertByTag.clear();
            pendingSut.clear();
        }
    }

    public static class SequenceTestSQLDataStorage extends TestSQLDataStorage {
        private boolean sequenceRestartSqlReturned;

        public SequenceTestSQLDataStorage(String name, TableRegistry registry) {
            super(name, registry);
        }

        @Override
        public void initialize() {
            super.initialize();
            sequenceRestartSqlReturned = false;
        }

        @Override
        public String getSequenceRestartSql() {
            if (sequenceRestartSqlReturned) {
                return "";
            }
            sequenceRestartSqlReturned = true;
            return "restart sequences";
        }
    }

    /**
     * Bean configured only through its fields: no getters and no setters.
     * <p>
     * The fields are mutable: {@code BeanPropertyInit} reassigns them reflectively, so they cannot
     * be final (the JIT would treat them as constants). They are package-private because
     * inspectors that only see direct writes otherwise report them as "may be final".
     */
    public static class FieldAccessBean {
        boolean activeFlag = false;
        PeriodDuration duration = PeriodDuration.valueOf("P1D");
        String text = "initial";
        List<String> currencies = new ArrayList<>(List.of("RUB"));
        String optional = "set";
        int count = 7;
    }

    /**
     * Bean configured through its JavaBean properties.
     */
    @Getter
    @Setter
    public static class PropertyAccessBean {
        private boolean enabled = false;
        private String label = "base";
    }

    /**
     * Bean with a setter of an incompatible type and a field of the target type: a property
     * assignment has to fall back to the field. The setter fails if it is called by mistake.
     */
    @Getter
    public static class SetterBean {
        @SuppressWarnings("FieldMayBeFinal")
        private String alias = "base";
        private String nullable;

        public void setAlias(Integer value) {
            throw new AssertionError("Incompatible setter must not be called");
        }
    }

    @RequiredArgsConstructor
    public static class SetterProbe {
        private final SetterBean bean;

        public Map<String, String> state() {
            Map<String, String> state = new LinkedHashMap<>();
            state.put("alias", bean.getAlias());
            state.put("nullable", String.valueOf(bean.getNullable()));
            return state;
        }
    }

    @RequiredArgsConstructor
    public static class FieldAccessProbe {
        private final FieldAccessBean bean;

        public Map<String, String> state() {
            Map<String, String> state = new LinkedHashMap<>();
            state.put("activeFlag", String.valueOf(bean.activeFlag));
            state.put("duration", String.valueOf(bean.duration));
            state.put("text", String.valueOf(bean.text));
            state.put("currencies", String.join("|", bean.currencies));
            state.put("optional", String.valueOf(bean.optional));
            state.put("count", String.valueOf(bean.count));
            return state;
        }
    }

    @RequiredArgsConstructor
    public static class PropertyAccessProbe {
        private final PropertyAccessBean bean;
        private final PropertyAccessBean proxiedBean;

        public Map<String, String> state() {
            Map<String, String> state = new LinkedHashMap<>();
            state.put("enabled", String.valueOf(bean.isEnabled()));
            state.put("label", bean.getLabel());
            state.put("proxyLabel", proxiedBean.getLabel());
            return state;
        }
    }
}
