package io.github.dimkich.integration.testing.util;

import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;
import org.xml.sax.EntityResolver;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParserFactory;

/**
 * Applies secure defaults to XML parsers that read test data and datasets.
 * <p>
 * The parsers must not read external entities or DTDs: a DOCTYPE in a parsed document would
 * otherwise allow resolving a local file or a network resource, and internal entities could expand
 * without bound. Documents without a DOCTYPE are parsed as before.
 */
@UtilityClass
@SuppressWarnings("HttpUrlsUsage")
public class XmlSecurity {
    private static final String EXTERNAL_GENERAL_ENTITIES = "http://xml.org/sax/features/external-general-entities";
    private static final String EXTERNAL_PARAMETER_ENTITIES = "http://xml.org/sax/features/external-parameter-entities";
    private static final String LOAD_EXTERNAL_DTD = "http://apache.org/xml/features/nonvalidating/load-external-dtd";
    private static final String DISALLOW_DOCTYPE_DECL = "http://apache.org/xml/features/disallow-doctype-decl";

    /**
     * Returns a SAX parser factory that rejects DOCTYPE declarations and does not resolve external
     * entities or external DTDs.
     *
     * @return configured SAX parser factory
     */
    @SneakyThrows
    public static SAXParserFactory createSaxParserFactory() {
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setXIncludeAware(false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature(DISALLOW_DOCTYPE_DECL, true);
        factory.setFeature(EXTERNAL_GENERAL_ENTITIES, false);
        factory.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
        factory.setFeature(LOAD_EXTERNAL_DTD, false);
        return factory;
    }

    /**
     * Configures a SAX reader with the same restrictions as {@link #createSaxParserFactory()}.
     *
     * @param reader SAX reader to configure
     * @throws SAXException if the parser does not support one of the features
     */
    public static void configure(XMLReader reader) throws SAXException {
        reader.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        reader.setFeature(DISALLOW_DOCTYPE_DECL, true);
        reader.setFeature(EXTERNAL_GENERAL_ENTITIES, false);
        reader.setFeature(EXTERNAL_PARAMETER_ENTITIES, false);
        reader.setFeature(LOAD_EXTERNAL_DTD, false);
    }

    /**
     * Returns an entity resolver that fails on any external entity reference instead of reading it.
     *
     * @return rejecting entity resolver
     */
    public static EntityResolver rejectingEntityResolver() {
        return (publicId, systemId) -> {
            throw new SAXException("External entity is not allowed: publicId=" + publicId
                    + ", systemId=" + systemId);
        };
    }
}
