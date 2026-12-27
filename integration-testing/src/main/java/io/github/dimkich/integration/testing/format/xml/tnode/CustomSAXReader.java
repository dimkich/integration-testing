package io.github.dimkich.integration.testing.format.xml.tnode;

import io.github.dimkich.integration.testing.util.XmlSecurity;
import lombok.SneakyThrows;
import org.dom4j.io.SAXContentHandler;
import org.dom4j.io.SAXReader;
import org.xml.sax.XMLReader;

public class CustomSAXReader extends SAXReader {
    @SneakyThrows
    public CustomSAXReader() {
        XmlSecurity.configure(getXMLReader());
        setEntityResolver(XmlSecurity.rejectingEntityResolver());
    }

    @Override
    protected SAXContentHandler createContentHandler(XMLReader reader) {
        return new CustomSAXContentHandler(getDocumentFactory(), new CustomElementHandler());
    }
}
