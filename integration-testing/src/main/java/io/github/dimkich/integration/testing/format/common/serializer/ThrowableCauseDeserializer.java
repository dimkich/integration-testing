package io.github.dimkich.integration.testing.format.common.serializer;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;
import java.lang.reflect.Constructor;

public class ThrowableCauseDeserializer extends StdDeserializer<Throwable> {
    public ThrowableCauseDeserializer(Class<? extends Throwable> type) {
        super(type);
    }

    @Override
    public Throwable deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonNode node = parser.getCodec().readTree(parser);
        String message = node.path("message").asText();
        try {
            Constructor<? extends Throwable> constructor =
                    handledType().asSubclass(Throwable.class).getDeclaredConstructor(Throwable.class);
            constructor.setAccessible(true);
            return constructor.newInstance(new MessageThrowable(message));
        } catch (ReflectiveOperationException e) {
            return (Throwable) context.handleInstantiationProblem(handledType(), message, e);
        }
    }

    private static final class MessageThrowable extends Throwable {
        private MessageThrowable(String message) {
            super(message);
        }

        @Override
        public String toString() {
            return getMessage();
        }
    }
}
