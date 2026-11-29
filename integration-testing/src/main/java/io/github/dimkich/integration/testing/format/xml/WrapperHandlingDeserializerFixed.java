package io.github.dimkich.integration.testing.format.xml;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.util.JsonParserDelegate;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.deser.BeanDeserializerBase;
import com.fasterxml.jackson.databind.deser.SettableBeanProperty;
import com.fasterxml.jackson.databind.jsontype.TypeDeserializer;
import com.fasterxml.jackson.dataformat.xml.deser.WrapperHandlingDeserializer;
import io.github.dimkich.integration.testing.format.util.JacksonUtils;
import io.github.dimkich.integration.testing.format.xml.token.XmlTokenBuffer.XmlTokenParser;

import java.io.IOException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

public class WrapperHandlingDeserializerFixed extends WrapperHandlingDeserializer {
    public WrapperHandlingDeserializerFixed(BeanDeserializerBase delegate) {
        super(delegate);
    }

    public WrapperHandlingDeserializerFixed(BeanDeserializerBase delegate, Set<String> namesToWrap) {
        super(delegate, namesToWrap);
    }

    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        configureBufferedParser(p);
        return super.deserialize(p, ctxt);
    }

    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt, Object intoValue) throws IOException {
        configureBufferedParser(p);
        return super.deserialize(p, ctxt, intoValue);
    }

    @Override
    public Object deserializeWithType(JsonParser p, DeserializationContext ctxt, TypeDeserializer typeDeserializer)
            throws IOException {
        configureBufferedParser(p);
        return super.deserializeWithType(p, ctxt, typeDeserializer);
    }

    /**
     * Applies virtual wrapping to the buffered XML parser.
     * <p>
     * {@link WrapperHandlingDeserializer} knows how to configure {@code FromXmlParser} and, since
     * Jackson 2.15, parsers implementing {@code ElementWrappable}. The buffered parser must work on
     * Jackson 2.14 as well, so it does not implement that interface and is configured here.
     */
    private void configureBufferedParser(JsonParser p) {
        if (_namesToWrap == null) {
            return;
        }
        JsonParser parser = p;
        while (parser instanceof JsonParserDelegate delegate) {
            parser = delegate.delegate();
        }
        if (!(parser instanceof XmlTokenParser xmlTokenParser)) {
            return;
        }
        JsonToken token = parser.currentToken();
        if (token == JsonToken.START_OBJECT || token == JsonToken.START_ARRAY || token == JsonToken.FIELD_NAME) {
            xmlTokenParser.addVirtualWrapping(_namesToWrap, _caseInsensitive);
        }
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property) throws JsonMappingException {
        JavaType vt = _type;
        if (vt == null) {
            vt = ctxt.constructType(_delegatee.handledType());
        }
        JsonDeserializer<?> del = ctxt.handleSecondaryContextualization(_delegatee, property, vt);
        BeanDeserializerBase newDelegatee = _verifyDeserType(del);

        // Let's go through the properties now...
        Iterator<SettableBeanProperty> it = newDelegatee.properties();
        HashSet<String> unwrappedNames = null;
        while (it.hasNext()) {
            SettableBeanProperty prop = it.next();
            JsonDeserializer<Object> valueDeserializer = prop.getValueDeserializer();
            if (valueDeserializer.handledType() == null || !JacksonUtils.isIndexedType(valueDeserializer.handledType())) {
                continue;
            }
            JsonInclude include = prop.getAnnotation(JsonInclude.class);
            if (include != null && include.value() == JsonInclude.Include.ALWAYS) {
                continue;
            }
            PropertyName wrapperName = prop.getWrapperName();
            // skip anything with wrapper (should work as is)
            if ((wrapperName != null) && (wrapperName != PropertyName.NO_NAME)) {
                continue;
            }
            if (unwrappedNames == null) {
                unwrappedNames = new HashSet<>();
            }
            // not optimal; should be able to use PropertyName...
            unwrappedNames.add(prop.getName());
            for (PropertyName alias : prop.findAliases(ctxt.getConfig())) {
                unwrappedNames.add(alias.getSimpleName());
            }
        }
        // Ok: if nothing to take care of, just return the delegatee...
        if (unwrappedNames == null) {
            return newDelegatee;
        }
        // Otherwise, create the thing that can deal with virtual wrapping
        return new WrapperHandlingDeserializerFixed(newDelegatee, unwrappedNames);
    }
}
