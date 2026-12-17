package io.github.dimkich.integration.testing.dbunit;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Cleanup;
import org.dbunit.dataset.Column;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.DefaultDataSet;
import org.dbunit.dataset.DefaultTable;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.datatype.DataType;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads JSON datasets in the format used by DBUnit:
 * <pre>{@code
 * {
 *   "users": [
 *     {"id": 1, "name": "Alice"},
 *     {"id": 2, "name": null}
 *   ]
 * }
 * }</pre>
 * The root must be an object mapping table names to arrays of row objects. A {@code null} row is
 * an empty row. Column order is the order of first appearance across all rows; a missing column in
 * a row is {@code NULL}. Scalar values are converted to text, nested objects and arrays to compact
 * JSON text.
 */
class JsonDatasetReader implements DatasetReader {
    private static final ObjectMapper MAPPER = createMapper();

    @Override
    public String getFormat() {
        return "json";
    }

    @Override
    public IDataSet read(Resource resource) throws DataSetException, IOException {
        @Cleanup InputStream input = resource.getInputStream();
        return read(input);
    }

    private static IDataSet read(InputStream input) throws DataSetException, IOException {
        JsonNode root = readTree(input);
        if (root == null || !root.isObject()) {
            throw new DataSetException("JSON dataset must be a JSON object at the root level");
        }

        DefaultDataSet dataSet = new DefaultDataSet();
        Iterator<Map.Entry<String, JsonNode>> fields = root.fields();
        Set<String> tableNames = new LinkedHashSet<>();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String tableName = field.getKey();
            if (!tableNames.add(tableName)) {
                throw new DataSetException("Duplicate table '" + tableName + "' in JSON dataset");
            }
            dataSet.addTable(readTable(tableName, field.getValue()));
        }
        return dataSet;
    }

    private static JsonNode readTree(InputStream input) throws DataSetException, IOException {
        try (JsonParser parser = MAPPER.getFactory().createParser(input)) {
            JsonNode root = MAPPER.readTree(parser);
            if (parser.nextToken() != null) {
                throw new DataSetException("JSON dataset must not contain content after the root object");
            }
            return root;
        } catch (JsonProcessingException e) {
            throw new DataSetException("Invalid JSON dataset: " + e.getOriginalMessage(), e);
        }
    }

    private static DefaultTable readTable(String tableName, JsonNode rowsNode) throws DataSetException {
        if (!rowsNode.isArray()) {
            throw new DataSetException("Table '" + tableName + "' must be a JSON array, but was "
                    + rowsNode.getNodeType());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        int rowIndex = 0;
        for (JsonNode rowNode : rowsNode) {
            if (rowNode.isNull()) {
                rows.add(new LinkedHashMap<>());
            } else if (rowNode.isObject()) {
                rows.add(readRow(tableName, rowIndex, rowNode));
            } else {
                throw new DataSetException("Row " + rowIndex + " of table '" + tableName
                        + "' must be a JSON object or null, but was " + rowNode.getNodeType());
            }
            rowIndex++;
        }

        Set<String> columnNames = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            columnNames.addAll(row.keySet());
        }
        Column[] columns = new Column[columnNames.size()];
        int columnIndex = 0;
        for (String columnName : columnNames) {
            columns[columnIndex++] = new Column(columnName, DataType.UNKNOWN);
        }

        DefaultTable table = new DefaultTable(tableName, columns);
        for (Map<String, Object> row : rows) {
            Object[] values = new Object[columns.length];
            for (int i = 0; i < columns.length; i++) {
                values[i] = row.get(columns[i].getColumnName());
            }
            table.addRow(values);
        }
        return table;
    }

    private static Map<String, Object> readRow(String tableName, int rowIndex, JsonNode rowNode) throws DataSetException {
        Map<String, Object> row = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = rowNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (row.containsKey(field.getKey())) {
                throw new DataSetException("Duplicate column '" + field.getKey() + "' in table '"
                        + tableName + "', row " + rowIndex);
            }
            row.put(field.getKey(), convertValue(field.getValue()));
        }
        return row;
    }

    private static Object convertValue(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isContainerNode()) {
            return value.toString();
        }
        return value.asText();
    }

    private static ObjectMapper createMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
        return mapper;
    }
}
