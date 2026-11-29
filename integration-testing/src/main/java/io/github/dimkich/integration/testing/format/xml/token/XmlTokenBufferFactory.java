package io.github.dimkich.integration.testing.format.xml.token;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.util.TokenBuffer;

/**
 * Creates the XML-aware {@link TokenBuffer} used for input buffering.
 * <p>
 * The implementation depends on the Jackson version: the base one is compatible with
 * Jackson 2.14, the 2.15+ one also carries {@code StreamReadConstraints}.
 */
public interface XmlTokenBufferFactory {
    TokenBuffer create(JsonParser p, DeserializationContext ctxt);
}
