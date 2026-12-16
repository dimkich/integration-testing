package io.github.dimkich.integration.testing.format.xml.polymorphic;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.util.JsonParserSequence;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.jsontype.TypeDeserializer;
import com.fasterxml.jackson.databind.jsontype.impl.AsPropertyTypeDeserializer;
import com.fasterxml.jackson.databind.util.TokenBuffer;
import com.fasterxml.jackson.dataformat.xml.deser.FromXmlParser;
import io.github.dimkich.integration.testing.format.common.type.TestTypeResolverBuilder;
import io.github.dimkich.integration.testing.format.util.JacksonUtils;
import io.github.dimkich.integration.testing.format.xml.fixed.FromXmlParserFixed;

import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.XMLEvent;
import java.io.IOException;

public class PolymorphicAsPropertyTypeDeserializer extends AsPropertyTypeDeserializer {
    private final TestTypeResolverBuilder builder;

    public PolymorphicAsPropertyTypeDeserializer(TestTypeResolverBuilder builder,
                                                 AsPropertyTypeDeserializer src, BeanProperty property) {
        super(src, property);
        this.builder = builder;
    }

    @Override
    public Object deserializeTypedFromAny(JsonParser p, DeserializationContext ctxt) throws IOException {
        String typeId = findType(p);
        if (p.hasToken(JsonToken.START_OBJECT) && builder.isCollection(typeId)) {
            JsonDeserializer<Object> deser = _findDeserializer(ctxt, typeId);
            return deser.deserialize(p, ctxt);
        }
        return deserializeTypedFromObject(p, ctxt);
    }

    @Override
    protected Object _deserializeTypedUsingDefaultImpl(JsonParser p, DeserializationContext ctxt,
                                                       TokenBuffer tb, String msg) throws IOException {
        if (_defaultImpl == null && _baseType != null && _baseType.getRawClass().isAssignableFrom(String.class)
                && p.hasToken(JsonToken.END_OBJECT) && (tb == null || tb.firstToken() == null)) {
            if (p instanceof FromXmlParserFixed fixed) {
                return fixed.getRawText();
            } else {
                throw new IllegalStateException("FromXmlParserFixed must be used");
            }
        }
        return super._deserializeTypedUsingDefaultImpl(p, ctxt, tb, msg);
    }

    protected String findType(JsonParser p) {
        if (p instanceof FromXmlParser fromXmlParser) {
            XMLStreamReader xmlStreamReader = fromXmlParser.getStaxReader();
            if (xmlStreamReader.getEventType() == XMLEvent.START_ELEMENT) {
                for (int i = 0; i < xmlStreamReader.getAttributeCount(); i++) {
                    String namespace = xmlStreamReader.getAttributeNamespace(i);
                    String localName = xmlStreamReader.getAttributeLocalName(i);
                    boolean matches;
                    if (namespace == null || namespace.isEmpty()) {
                        matches = _typePropertyName.equals(localName);
                    } else {
                        matches = _typePropertyName.equals("{" + namespace + "}" + localName);
                    }
                    if (matches) {
                        return xmlStreamReader.getAttributeValue(i);
                    }
                }
            }
        }
        return null;
    }

    @Override
    protected Object _deserializeTypedForId(JsonParser p, DeserializationContext ctxt, TokenBuffer tb, String typeId) throws IOException {
        JsonDeserializer<Object> deser = _findDeserializer(ctxt, typeId);
        if (_typeIdVisible) {
            if (tb == null) {
                tb = ctxt.bufferForInputBuffering(p);
            }
            tb.writeFieldName(p.currentName());
            tb.writeString(typeId);
        }
        if (deser.handledType() != null && JacksonUtils.isIndexedType(deser.handledType())) {
            if (tb == null) {
                tb = ctxt.bufferForInputBuffering(p);
            }
            p.nextToken();
            tb.writeStartObject();
            while (p.currentToken() != JsonToken.END_OBJECT) {
                tb.copyCurrentStructure(p);
                p.nextToken();
            }
            tb.writeEndObject();
        }
        if (tb != null) {
            p.clearCurrentToken();
            p = JsonParserSequence.createFlattened(false, tb.asParser(p), p);
        }
        if (p.currentToken() != JsonToken.END_OBJECT) {
            p.nextToken();
        }
        boolean isWrapped = p.currentToken() == JsonToken.FIELD_NAME && "".equals(p.currentName());
        if (isWrapped) {
            p.nextToken();
        }
        if (p.currentToken() == JsonToken.END_OBJECT) {
            Class<?> rawType = deser.handledType();
            if (rawType == Character.class || rawType == char.class) {
                return ' ';
            }
            return deser.getEmptyValue(ctxt);
        }
        Object bean = deser.deserialize(p, ctxt);
        if (isWrapped && p.currentToken() != JsonToken.END_OBJECT) {
            p.nextToken();
        }
        return bean;
    }

    @Override
    public TypeDeserializer forProperty(BeanProperty prop) {
        return (prop == _property) ? this : new PolymorphicAsPropertyTypeDeserializer(builder, this, prop);
    }
}