package io.github.dimkich.integration.testing.format.xml.tnode;

import io.github.dimkich.integration.testing.util.XmlSecurity;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/**
 * Parses an XML document into the node tree with the same security restrictions
 * as {@link XmlSecurity}: DOCTYPE declarations and external entities are rejected.
 */
@UtilityClass
@SuppressWarnings("HttpUrlsUsage")
class TNodeReader {
    private static final String LEXICAL_HANDLER = "http://xml.org/sax/properties/lexical-handler";

    @SneakyThrows
    DocumentNode read(File file) {
        try (InputStream stream = new FileInputStream(file)) {
            return read(stream);
        }
    }

    @SneakyThrows
    DocumentNode read(InputStream stream) {
        SAXParserFactory factory = XmlSecurity.createSaxParserFactory();
        factory.setNamespaceAware(true);
        SAXParser parser = factory.newSAXParser();
        XMLReader reader = parser.getXMLReader();
        XmlSecurity.configure(reader);
        reader.setEntityResolver(XmlSecurity.rejectingEntityResolver());
        TNodeContentHandler handler = new TNodeContentHandler();
        reader.setContentHandler(handler);
        reader.setProperty(LEXICAL_HANDLER, handler);
        reader.setErrorHandler(handler);
        reader.parse(new InputSource(stream));
        return handler.getDocument();
    }
}
