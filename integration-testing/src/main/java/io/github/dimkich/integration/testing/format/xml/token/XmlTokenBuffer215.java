package io.github.dimkich.integration.testing.format.xml.token;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonStreamContext;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.ObjectCodec;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.util.TokenBuffer;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Buffers XML input for Jackson 2.15+.
 * <p>
 * Jackson 2.15 added {@code TokenBuffer.asParser(StreamReadConstraints)} and databind started
 * calling it from {@code UnwrappedPropertyHandler} and polymorphic buffering. The base
 * {@link XmlTokenBuffer} compiles against Jackson 2.14 and cannot override that method, so this
 * subclass does it and is only loaded when {@code StreamReadConstraints} is present.
 */
public class XmlTokenBuffer215 extends XmlTokenBuffer {
    public XmlTokenBuffer215(JsonParser p, DeserializationContext ctxt) {
        super(p, ctxt);
    }

    @Override
    public JsonParser asParser(ObjectCodec codec) {
        return new XmlTokenParser215(_first, codec, _hasNativeTypeIds, _hasNativeObjectIds, _parentContext,
                currentToken, _streamReadConstraints);
    }

    @Override
    public JsonParser asParser(StreamReadConstraints streamReadConstraints) {
        return new XmlTokenParser215(_first, _objectCodec, _hasNativeTypeIds, _hasNativeObjectIds, _parentContext,
                currentToken, streamReadConstraints);
    }

    @Override
    public JsonParser asParser(JsonParser src) {
        XmlTokenParser215 p = new XmlTokenParser215(_first, src.getCodec(), _hasNativeTypeIds, _hasNativeObjectIds,
                _parentContext, currentToken, src.streamReadConstraints());
        p.setLocation(src.currentTokenLocation());
        return p;
    }

    /**
     * Parser over a buffered XML token stream that also exposes stream read constraints.
     * <p>
     * Nested into the buffer because {@link TokenBuffer.Segment} is a protected nested type of
     * {@link TokenBuffer}.
     */
    public static class XmlTokenParser215 extends XmlTokenParser {
        private final StreamReadConstraints streamReadConstraints;

        private XmlTokenParser215(TokenBuffer.Segment firstSeg, ObjectCodec codec, boolean hasNativeTypeIds,
                                 boolean hasNativeObjectIds, JsonStreamContext parentContext, JsonToken currentToken,
                                 StreamReadConstraints streamReadConstraints) {
            super(firstSeg, codec, hasNativeTypeIds, hasNativeObjectIds, parentContext, currentToken);
            this.streamReadConstraints = streamReadConstraints;
        }

        @Override
        public StreamReadConstraints streamReadConstraints() {
            return streamReadConstraints;
        }

        @Override
        public BigInteger getBigIntegerValue() throws IOException {
            Number n = getNumberValue(true);
            if (n instanceof BigDecimal bd) {
                streamReadConstraints.validateBigIntegerScale(bd.scale());
            }
            return super.getBigIntegerValue();
        }
    }
}
