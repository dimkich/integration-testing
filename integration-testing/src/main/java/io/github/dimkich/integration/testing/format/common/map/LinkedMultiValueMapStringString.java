package io.github.dimkich.integration.testing.format.common.map;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import lombok.NoArgsConstructor;
import org.springframework.util.LinkedMultiValueMap;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@NoArgsConstructor
@JsonDeserialize(using = LinkedMultiValueMapStringString.MultiValueMapDeserializer.class)
public class LinkedMultiValueMapStringString extends LinkedMultiValueMap<String, String> {
    public LinkedMultiValueMapStringString(Map<String, List<String>> otherMap) {
        super(otherMap);
    }

    static class MultiValueMapDeserializer extends JsonDeserializer<LinkedMultiValueMapStringString> {
        @Override
        public LinkedMultiValueMapStringString deserialize(JsonParser p, DeserializationContext context)
                throws IOException {
            return read(p, new LinkedMultiValueMapStringString());
        }
    }

    /**
     * Reads a flat multi-value map: a field with a scalar value adds one entry, and a field with
     * an array adds one entry per element. Repeated fields are also accepted.
     *
     * @param p   parser positioned at the object or value
     * @param map target map
     * @param <T> map type
     * @return the same map instance
     * @throws IOException when the parser fails
     */
    public static <T extends LinkedMultiValueMap<String, String>> T read(JsonParser p, T map) throws IOException {
        if (p.currentToken() == JsonToken.VALUE_STRING) {
            return map;
        }
        do {
            if (p.currentToken() == JsonToken.FIELD_NAME) {
                String fieldName = p.currentName();
                p.nextToken();
                if (p.currentToken() == JsonToken.START_ARRAY) {
                    while (p.nextToken() != JsonToken.END_ARRAY) {
                        map.add(fieldName, p.getValueAsString());
                    }
                } else {
                    map.add(fieldName, p.getValueAsString());
                }
            }
        } while (p.nextToken() != JsonToken.END_OBJECT);
        return map;
    }
}
