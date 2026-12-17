package io.github.dimkich.integration.testing.dbunit;

import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.csv.CsvURLDataSet;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.net.URI;

/**
 * Reads DBUnit CSV datasets from a directory.
 */
class CsvDatasetReader implements DatasetReader {
    @Override
    public String getFormat() {
        return "csv";
    }

    @Override
    public IDataSet read(Resource resource) throws DataSetException, IOException {
        String base = resource.getURL().toExternalForm();
        if (!base.endsWith("/")) {
            base += "/";
        }
        return new CsvURLDataSet(URI.create(base).toURL());
    }
}
