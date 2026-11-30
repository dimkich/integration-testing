package io.github.dimkich.integration.testing.format.xml.version;

public interface XmlMigration {
    @SuppressWarnings("RedundantThrows")
    void migrate(String path) throws Exception;
}
