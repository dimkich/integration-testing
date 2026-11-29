package io.github.dimkich.integration.testing.format.xml.token;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.util.TokenBuffer;

public final class XmlTokenBufferFactory215 implements XmlTokenBufferFactory {
    @Override
    public TokenBuffer create(JsonParser p, DeserializationContext ctxt) {
        return new XmlTokenBuffer215(p, ctxt);
    }
}
