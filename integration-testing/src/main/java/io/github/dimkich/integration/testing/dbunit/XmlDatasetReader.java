package io.github.dimkich.integration.testing.dbunit;

import lombok.Cleanup;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.xml.XmlDataSet;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

/**
 * Reads DBUnit XML datasets.
 */
class XmlDatasetReader implements DatasetReader {
    @Override
    public String getFormat() {
        return "xml";
    }

    @Override
    public IDataSet read(Resource resource) throws DataSetException, IOException {
        @Cleanup InputStream input = resource.getInputStream();
        return new XmlDataSet(input);
    }
}
