package io.github.dimkich.integration.testing.dbunit;

import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.ReplacementDataSet;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.lang.Nullable;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Loads datasets in built-in and custom formats from classpath resources.
 * <p>
 * Optional {@link DbUnitProperties} passed to {@link #read(DatasetPath, DbUnitProperties)} configure
 * the flat XML reader and apply replacement rules to every loaded dataset, including custom
 * {@link DatasetReader} implementations.
 */
public class DatasetLoader {
    private static final DatasetReader DEFAULT_READER = new HumanXmlDatasetReader();

    private final Map<String, DatasetReader> readers = new LinkedHashMap<>();

    /**
     * Creates a loader with all built-in formats and the given custom readers.
     *
     * @param customReaders custom dataset readers
     * @throws IllegalArgumentException if a format name is empty or already registered
     */
    public DatasetLoader(List<DatasetReader> customReaders) {
        register(DEFAULT_READER);
        register(new FlatXmlDatasetReader());
        register(new XmlDatasetReader());
        register(new YamlDatasetReader());
        register(new JsonDatasetReader());
        register(new CsvDatasetReader());
        register(new XlsDatasetReader());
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
     * Reads a dataset without DBUnit settings.
     *
     * @param dataset dataset path and format
     * @return parsed data set
     * @throws DataSetException if the dataset is invalid
     * @throws IOException if the resource cannot be read
     */
    public IDataSet read(DatasetPath dataset) throws DataSetException, IOException {
        return read(dataset, null);
    }

    /**
     * Reads a dataset with explicit DBUnit settings.
     * <p>
     * Flat XML datasets receive the configured {@code flatXml} reader options; all readers,
     * built-in and custom, receive the replacement rules when they are not empty. Without
     * properties the dataset is read as is.
     *
     * @param dataset    dataset path and format
     * @param properties DBUnit settings for this read, or {@code null} to read without settings
     * @return parsed data set
     * @throws DataSetException if the dataset is invalid
     * @throws IOException if the resource cannot be read
     */
    public IDataSet read(DatasetPath dataset, @Nullable DbUnitProperties properties)
            throws DataSetException, IOException {
        DatasetReader reader = resolveReader(dataset);
        String path = dataset.getPath();
        String format = reader.getFormat();
        Resource resource = new ClassPathResource(path);
        try {
            IDataSet dataSet = readDataSet(reader, resource, properties);
            return applyReplacement(dataSet, properties == null ? null : properties.getReplacement());
        } catch (IOException e) {
            throw new IOException("Failed to read " + format + " dataset '" + path + "': " + e.getMessage(), e);
        } catch (DataSetException | RuntimeException e) {
            throw new DataSetException("Failed to read " + format + " dataset '" + path + "': " + e.getMessage(), e);
        }
    }

    private IDataSet readDataSet(DatasetReader reader, Resource resource,
                                 @Nullable DbUnitProperties properties)
            throws DataSetException, IOException {
        if (reader instanceof FlatXmlDatasetReader flatXmlReader) {
            return flatXmlReader.read(resource, properties == null ? null : properties.getFlatXml());
        }
        return reader.read(resource);
    }

    private IDataSet applyReplacement(IDataSet dataSet,
                                      @Nullable DbUnitProperties.ReplacementProperties replacement) {
        if (replacement == null || replacement.isEmpty()) {
            return dataSet;
        }
        ReplacementDataSet decorated = new ReplacementDataSet(dataSet);
        if (replacement.getObjects() != null) {
            replacement.getObjects().forEach(decorated::addReplacementObject);
        }
        if (replacement.getNullTokens() != null) {
            for (String token : replacement.getNullTokens()) {
                decorated.addReplacementObject(token, null);
            }
        }
        if (replacement.getSubstrings() != null) {
            replacement.getSubstrings().forEach(decorated::addReplacementSubstring);
        }
        if (replacement.getStrictReplacement() != null) {
            decorated.setStrictReplacement(replacement.getStrictReplacement());
        }
        return decorated;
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
