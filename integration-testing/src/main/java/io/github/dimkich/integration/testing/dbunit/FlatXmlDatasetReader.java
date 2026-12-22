package io.github.dimkich.integration.testing.dbunit;

import lombok.Cleanup;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.xml.FlatXmlDataSetBuilder;
import org.springframework.core.io.Resource;
import org.springframework.lang.Nullable;

import java.io.IOException;
import java.io.InputStream;

/**
 * Reads DBUnit flat XML datasets.
 */
class FlatXmlDatasetReader implements DatasetReader {
    @Override
    public String getFormat() {
        return "flatXml";
    }

    @Override
    public IDataSet read(Resource resource) throws DataSetException, IOException {
        return read(resource, null);
    }

    /**
     * Reads a flat XML dataset with optional reader settings.
     * <p>
     * When no settings are given, column sensing stays enabled as before. For explicit settings,
     * table name case sensitivity and DTD metadata are only changed when their values are non-null,
     * keeping the DBUnit defaults otherwise.
     *
     * @param resource   dataset resource
     * @param properties flat XML settings, or {@code null} for defaults
     * @return parsed data set
     * @throws DataSetException if the XML is not a valid flat XML dataset
     * @throws IOException if the resource cannot be read
     */
    IDataSet read(Resource resource, @Nullable DbUnitProperties.FlatXmlProperties properties)
            throws DataSetException, IOException {
        FlatXmlDataSetBuilder builder = new FlatXmlDataSetBuilder();
        builder.setColumnSensing(properties == null || properties.getColumnSensing() == null
                || properties.getColumnSensing());
        if (properties != null) {
            if (properties.getCaseSensitiveTableNames() != null) {
                builder.setCaseSensitiveTableNames(properties.getCaseSensitiveTableNames());
            }
            if (properties.getDtdMetadata() != null) {
                builder.setDtdMetadata(properties.getDtdMetadata());
            }
        }
        @Cleanup InputStream input = resource.getInputStream();
        return builder.build(input);
    }
}
