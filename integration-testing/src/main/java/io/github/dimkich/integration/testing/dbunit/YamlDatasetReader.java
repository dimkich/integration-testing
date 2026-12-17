package io.github.dimkich.integration.testing.dbunit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Cleanup;
import org.dbunit.dataset.Column;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.DefaultDataSet;
import org.dbunit.dataset.DefaultTable;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.ITable;
import org.dbunit.dataset.yaml.YamlDataSet;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.Map;

/**
 * Reads DBUnit YAML datasets.
 */
class YamlDatasetReader implements DatasetReader {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    @Override
    public String getFormat() {
        return "yaml";
    }

    @Override
    public IDataSet read(Resource resource) throws DataSetException, IOException {
        @Cleanup InputStream input = resource.getInputStream();
        return normalizeValues(new YamlDataSet(input));
    }

    private static IDataSet normalizeValues(IDataSet source) throws DataSetException {
        DefaultDataSet result = new DefaultDataSet();
        for (String tableName : source.getTableNames()) {
            ITable table = source.getTable(tableName);
            Column[] columns = table.getTableMetaData().getColumns();
            DefaultTable target = new DefaultTable(table.getTableMetaData());
            for (int row = 0; row < table.getRowCount(); row++) {
                Object[] values = new Object[columns.length];
                for (int i = 0; i < columns.length; i++) {
                    values[i] = normalizeValue(table.getValue(row, columns[i].getColumnName()));
                }
                target.addRow(values);
            }
            result.addTable(target);
        }
        return result;
    }

    private static Object normalizeValue(Object value) throws DataSetException {
        if (value instanceof Map<?, ?> || value instanceof Collection<?>) {
            try {
                return JSON_MAPPER.writeValueAsString(value);
            } catch (JsonProcessingException e) {
                throw new DataSetException("Failed to serialize YAML value as JSON", e);
            }
        }
        return value;
    }
}
