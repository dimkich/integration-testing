package io.github.dimkich.integration.testing.format.xml.token;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.util.TokenBuffer;

/**
 * Selects the XML token buffer implementation for the Jackson version on the classpath.
 * <p>
 * The base buffer is compatible with Jackson 2.14. Jackson 2.15 added
 * {@code StreamReadConstraints}, which the base buffer must not reference, so the 2.15+ subclass
 * is loaded by name only when that class is present. A missing 2.15+ implementation fails fast:
 * silently falling back to the base buffer would break {@code @JsonUnwrapped} deserialization.
 */
public final class XmlTokenBufferSupport {
    private static final String STREAM_READ_CONSTRAINTS = "com.fasterxml.jackson.core.StreamReadConstraints";
    private static final String FACTORY_215 =
            "io.github.dimkich.integration.testing.format.xml.token.XmlTokenBufferFactory215";

    private static final boolean JACKSON_215 = isStreamReadConstraintsAvailable();
    private static final XmlTokenBufferFactory FACTORY = createFactory();

    private XmlTokenBufferSupport() {
    }

    public static TokenBuffer create(JsonParser p, DeserializationContext ctxt) {
        return FACTORY.create(p, ctxt);
    }

    public static boolean isJackson215() {
        return JACKSON_215;
    }

    private static boolean isStreamReadConstraintsAvailable() {
        try {
            Class.forName(STREAM_READ_CONSTRAINTS, false, XmlTokenBufferSupport.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static XmlTokenBufferFactory createFactory() {
        if (!JACKSON_215) {
            return new DefaultXmlTokenBufferFactory();
        }
        try {
            Class<?> type = Class.forName(FACTORY_215, true, XmlTokenBufferSupport.class.getClassLoader());
            return (XmlTokenBufferFactory) type.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Jackson 2.15+ is present but the XML token buffer "
                    + "implementation cannot be loaded", e);
        }
    }
}
