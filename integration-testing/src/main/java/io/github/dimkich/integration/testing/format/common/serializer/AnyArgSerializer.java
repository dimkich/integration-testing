package io.github.dimkich.integration.testing.format.common.serializer;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.jsontype.TypeSerializer;
import com.fasterxml.jackson.dataformat.xml.ser.ToXmlGenerator;
import io.github.dimkich.integration.testing.execution.AnyArg;

import java.io.IOException;

/**
 * Writes a positional wildcard argument as {@code <arg any="true"/>} in XML.
 */
public class AnyArgSerializer extends JsonSerializer<AnyArg> {
    @Override
    public void serialize(AnyArg value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        gen.writeStartObject(value);
        if (gen instanceof ToXmlGenerator xml) {
            writeXmlAttribute(xml);
        } else {
            gen.writeBooleanField("any", true);
        }
        gen.writeEndObject();
    }

    @Override
    public void serializeWithType(AnyArg value, JsonGenerator gen, SerializerProvider serializers,
                                  TypeSerializer typeSer) throws IOException {
        serialize(value, gen, serializers);
    }

    private void writeXmlAttribute(ToXmlGenerator xml) throws IOException {
        xml.setNextIsAttribute(true);
        xml.writeStringField("any", "true");
        xml.setNextIsAttribute(false);
    }
}
