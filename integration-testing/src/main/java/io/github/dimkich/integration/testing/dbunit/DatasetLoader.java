package io.github.dimkich.integration.testing.dbunit;

import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Loads datasets in built-in and custom formats from classpath resources.
 */
public class DatasetLoader {
    private static final DatasetReader DEFAULT_READER = new HumanXmlDatasetReader();

    private static final List<DatasetReader> BUILT_IN_READERS = List.of(
            DEFAULT_READER,
            new FlatXmlDatasetReader(),
            new XmlDatasetReader(),
            new YamlDatasetReader(),
            new JsonDatasetReader(),
            new CsvDatasetReader(),
            new XlsDatasetReader());

    private final Map<String, DatasetReader> readers;

    /**
     * Creates a loader with all built-in formats and the given custom readers.
     *
     * @param customReaders custom dataset readers
     * @throws IllegalArgumentException if a format name is empty or already registered
     */
    public DatasetLoader(List<DatasetReader> customReaders) {
        this.readers = new LinkedHashMap<>();
        for (DatasetReader reader : BUILT_IN_READERS) {
            register(reader);
        }
        if (customReaders != null) {
            for (DatasetReader reader : customReaders) {
                register(reader);
            }
        }
    }

    /**
     * Validates a dataset path and resolves its canonical format name.
     *
     * @param dataset dataset path and optional format
     * @return normalized dataset with an explicit canonical format
     * @throws IllegalArgumentException if the path or format is invalid
     */
    public DatasetPath normalize(DatasetPath dataset) {
        DatasetReader reader = resolveReader(dataset);
        return DatasetPath.of(dataset.getPath(), reader.getFormat());
    }

    /**
     * Reads a dataset and adds the path and format to any read error.
     *
     * @param dataset dataset path and format
     * @return parsed data set
     * @throws DataSetException if the dataset is invalid
     * @throws IOException if the resource cannot be read
     */
    public IDataSet read(DatasetPath dataset) throws DataSetException, IOException {
        DatasetReader reader = resolveReader(dataset);
        String path = dataset.getPath();
        String format = reader.getFormat();
        Resource resource = new ClassPathResource(path);
        try {
            return reader.read(resource);
        } catch (IOException e) {
            throw new IOException("Failed to read " + format + " dataset '" + path + "': " + e.getMessage(), e);
        } catch (DataSetException | RuntimeException e) {
            throw new DataSetException("Failed to read " + format + " dataset '" + path + "': " + e.getMessage(), e);
        }
    }

    private DatasetReader resolveReader(DatasetPath dataset) {
        String path = dataset.getPath();
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Dataset path must not be empty");
        }
        String format = dataset.getFormat();
        if (format == null) {
            format = DEFAULT_READER.getFormat();
        } else if (format.isBlank()) {
            throw new IllegalArgumentException("Dataset format must not be empty for path '" + path + "'");
        }
        DatasetReader reader = findReader(format);
        if (reader == null) {
            throw new IllegalArgumentException("Unsupported dataset format '" + format + "' for path '"
                    + path + "'. Supported: " + supportedFormats());
        }
        return reader;
    }

    private void register(DatasetReader reader) {
        String format = reader.getFormat();
        if (format == null || format.isBlank()) {
            throw new IllegalArgumentException("Dataset format name must not be empty: " + reader.getClass().getName());
        }
        String key = format.trim().toLowerCase(Locale.ROOT);
        if (readers.containsKey(key)) {
            throw new IllegalArgumentException("Dataset format '" + format + "' is already registered");
        }
        readers.put(key, reader);
    }

    private DatasetReader findReader(String format) {
        return readers.get(format.trim().toLowerCase(Locale.ROOT));
    }

    private String supportedFormats() {
        return readers.values().stream()
                .map(DatasetReader::getFormat)
                .collect(Collectors.joining(", "));
    }
}
