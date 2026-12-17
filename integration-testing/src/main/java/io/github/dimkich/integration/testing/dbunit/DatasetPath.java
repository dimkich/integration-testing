package io.github.dimkich.integration.testing.dbunit;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlText;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A dataset classpath path and its format. Used both in the XML setup configuration and in the
 * normalized setup state.
 * <p>
 * XML example:
 * <pre>{@code
 * <dbUnitPath>db-data.xml</dbUnitPath>
 * <dbUnitPath format="json">db-data.json</dbUnitPath>
 * }</pre>
 */
@Data
@NoArgsConstructor
public class DatasetPath {
    /**
     * Classpath path to the dataset file or directory. For CSV it points to a directory containing
     * {@code table-ordering.txt}.
     */
    @JacksonXmlText
    private String path;

    /**
     * Dataset format name. Built-in formats are {@code humanXml}, {@code flatXml}, {@code xml},
     * {@code yaml}, {@code json}, {@code csv} and {@code xls}; custom formats are provided by
     * {@link DatasetReader} beans. When omitted, {@code humanXml} is used.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String format;

    /**
     * Creates a dataset path without a format. Jackson XML reports an element without attributes
     * as a string, so this delegating creator keeps {@code <dbUnitPath>path</dbUnitPath>} working.
     * @param path classpath path
     */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public DatasetPath(String path) {
        this.path = path;
    }

    /**
     * Creates a dataset path with an explicit format.
     * @param path classpath path
     * @param format format name or {@code null} for the default
     * @return dataset path
     */
    public static DatasetPath of(String path, String format) {
        DatasetPath dataset = new DatasetPath();
        dataset.setPath(path);
        dataset.setFormat(format);
        return dataset;
    }
}
