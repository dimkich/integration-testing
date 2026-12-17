package io.github.dimkich.integration.testing.dbunit;

import lombok.Cleanup;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

/**
 * Reads the legacy human-readable XML dataset.
 */
class HumanXmlDatasetReader implements DatasetReader {
    @Override
    public String getFormat() {
        return "humanXml";
    }

    @Override
    public IDataSet read(Resource resource) throws DataSetException, IOException {
        @Cleanup InputStream input = resource.getInputStream();
        return new HumanReadableXmlDataSet(input);
    }
}
