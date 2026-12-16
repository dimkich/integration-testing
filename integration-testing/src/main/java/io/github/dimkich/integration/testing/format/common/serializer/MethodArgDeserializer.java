package io.github.dimkich.integration.testing.format.common.serializer;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.util.JsonParserDelegate;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.jsontype.TypeDeserializer;
import com.fasterxml.jackson.databind.util.TokenBuffer;
import com.fasterxml.jackson.dataformat.xml.deser.FromXmlParser;
import io.github.dimkich.integration.testing.execution.AnyArg;
import io.github.dimkich.integration.testing.format.xml.AttributeAwareParser;

import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.XMLEvent;
import java.io.IOException;

/**
 * Deserializes a single method argument and recognizes the XML positional wildcard
 * {@code <arg any="true"/>}.
 */
public class MethodArgDeserializer extends StdDeserializer<Object> implements ContextualDeserializer {
    private final JsonDeserializer<Object> delegate;

    public MethodArgDeserializer() {
        this(null);
    }

    private MethodArgDeserializer(JsonDeserializer<Object> delegate) {
        super(Object.class);
        this.delegate = delegate;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property)
            throws JsonMappingException {
        JsonDeserializer<Object> delegate = ctxt.findRootValueDeserializer(ctxt.constructType(Object.class));
        return new MethodArgDeserializer(delegate);
    }

    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        if (isAnyArg(p)) {
            consumeElement(p);
            return AnyArg.INSTANCE;
        }
        if (needsBuffering(p)) {
            return deserializeBuffered(p, ctxt, null);
        }
        return delegate.deserialize(p, ctxt);
    }

    @Override
    public Object deserializeWithType(JsonParser p, DeserializationContext ctxt, TypeDeserializer typeDeserializer)
            throws IOException {
        if (isAnyArg(p)) {
            consumeElement(p);
            return AnyArg.INSTANCE;
        }
        if (needsBuffering(p)) {
            return deserializeBuffered(p, ctxt, typeDeserializer);
        }
        return typeDeserializer.deserializeTypedFromAny(p, ctxt);
    }

    private boolean needsBuffering(JsonParser p) {
        return p.currentToken() == JsonToken.START_OBJECT && !(unwrap(p) instanceof FromXmlParser);
    }

    private Object deserializeBuffered(JsonParser p, DeserializationContext ctxt, TypeDeserializer typeDeserializer)
            throws IOException {
        TokenBuffer buffer = ctxt.bufferForInputBuffering(p);
        buffer.copyCurrentStructure(p);
        if (isBufferedAnyArg(buffer, p)) {
            return AnyArg.INSTANCE;
        }
        JsonParser buffered = buffer.asParser(p);
        buffered.nextToken();
        if (typeDeserializer != null) {
            return typeDeserializer.deserializeTypedFromAny(buffered, ctxt);
        }
        return delegate.deserialize(buffered, ctxt);
    }

    private boolean isBufferedAnyArg(TokenBuffer buffer, JsonParser source) throws IOException {
        JsonParser inspector = buffer.asParser(source);
        if (inspector.nextToken() != JsonToken.START_OBJECT) {
            return false;
        }
        if (inspector.nextToken() != JsonToken.FIELD_NAME || !"any".equals(inspector.currentName())) {
            return false;
        }
        if (unwrap(source) instanceof AttributeAwareParser) {
            JsonParser unwrapped = unwrap(inspector);
            if (!(unwrapped instanceof AttributeAwareParser attributeAware)
                    || !attributeAware.isCurrentTokenAttribute()) {
                return false;
            }
        }
        JsonToken valueToken = inspector.nextToken();
        boolean any = valueToken == JsonToken.VALUE_TRUE
                || valueToken == JsonToken.VALUE_STRING && "true".equals(inspector.getText());
        if (!any) {
            return false;
        }
        return inspector.nextToken() == JsonToken.END_OBJECT;
    }

    private JsonParser unwrap(JsonParser p) {
        JsonParser current = p;
        while (current instanceof JsonParserDelegate parserDelegate) {
            current = parserDelegate.delegate();
        }
        return current;
    }

    private void consumeElement(JsonParser p) throws IOException {
        JsonToken token = p.currentToken();
        if (token != JsonToken.START_OBJECT && token != JsonToken.START_ARRAY) {
            return;
        }
        int depth = 1;
        while (depth > 0) {
            token = p.nextToken();
            if (token == JsonToken.START_OBJECT || token == JsonToken.START_ARRAY) {
                depth++;
            } else if (token == JsonToken.END_OBJECT || token == JsonToken.END_ARRAY) {
                depth--;
            }
        }
    }

    private boolean isAnyArg(JsonParser p) {
        if (!(unwrap(p) instanceof FromXmlParser fromXmlParser)) {
            return false;
        }
        XMLStreamReader reader = fromXmlParser.getStaxReader();
        if (reader.getEventType() != XMLEvent.START_ELEMENT) {
            return false;
        }
        for (int i = 0; i < reader.getAttributeCount(); i++) {
            String namespace = reader.getAttributeNamespace(i);
            String localName = reader.getAttributeLocalName(i);
            boolean matches = namespace == null || namespace.isEmpty()
                    ? "any".equals(localName)
                    : "any".equals("{" + namespace + "}" + localName);
            if (matches) {
                return Boolean.parseBoolean(reader.getAttributeValue(i));
            }
        }
        return false;
    }
}
