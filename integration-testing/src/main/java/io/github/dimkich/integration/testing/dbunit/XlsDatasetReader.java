package io.github.dimkich.integration.testing.dbunit;

import lombok.Cleanup;
import org.dbunit.dataset.DataSetException;
import org.dbunit.dataset.IDataSet;
import org.dbunit.dataset.excel.XlsDataSet;
import org.springframework.core.io.Resource;
import org.springframework.util.ClassUtils;

import java.io.IOException;
import java.io.InputStream;

/**
 * Reads DBUnit Excel datasets; requires Apache POI on the classpath.
 */
class XlsDatasetReader implements DatasetReader {
    private static final String POI_WORKBOOK_CLASS = "org.apache.poi.ss.usermodel.Workbook";

    @Override
    public String getFormat() {
        return "xls";
    }

    @Override
    public IDataSet read(Resource resource) throws DataSetException, IOException {
        if (!ClassUtils.isPresent(POI_WORKBOOK_CLASS, XlsDatasetReader.class.getClassLoader())) {
            throw new DataSetException("XLS dataset requires Apache POI on the classpath");
        }
        @Cleanup InputStream input = resource.getInputStream();
        return new XlsDataSet(input);
    }
}
