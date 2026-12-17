package io.github.dimkich.integration.testing.dbunit;

import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.springframework.core.io.Resource;

import java.io.IOException;

/**
 * Extension point for a dataset format. Built-in formats are registered by the framework;
 * custom readers are collected from Spring beans implementing this interface.
 * <p>
 * Java example:
 * <pre>{@code
 * @Bean
 * DatasetReader myDatasetReader() {
 *     return new DatasetReader() {
 *         @Override
 *         public String getFormat() {
 *             return "myFormat";
 *         }
 *
 *         @Override
 *         public IDataSet read(Resource resource) throws DataSetException, IOException {
 *             ...
 *         }
 *     };
 * }
 * }</pre>
 * XML configuration example:
 * <pre>{@code
 * <dbUnitPath format="myFormat">db-data.my</dbUnitPath>
 * }</pre>
 */
public interface DatasetReader {
    /**
     * Dataset format name. The name is matched case-insensitively in the configuration.
     *
     * @return unique format name
     */
    String getFormat();

    /**
     * Reads a dataset from the resource.
     *
     * @param resource classpath resource
     * @return parsed data set
     * @throws DataSetException if the file content is not a valid dataset
     * @throws IOException if the resource cannot be read
     */
    IDataSet read(Resource resource) throws DataSetException, IOException;
}
