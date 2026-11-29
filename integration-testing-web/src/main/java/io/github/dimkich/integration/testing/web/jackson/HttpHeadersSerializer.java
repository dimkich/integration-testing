package io.github.dimkich.integration.testing.web.jackson;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Serializes HTTP headers in case-insensitive key order, so the same test data works with MockMvc
 * and a real HTTP server, which return headers in different order.
 */
public class HttpHeadersSerializer extends JsonSerializer<HttpHeaders> {
    @Override
    public void serialize(HttpHeaders headers, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        List<Map.Entry<String, List<String>>> entries = new ArrayList<>();
        headers.forEach((name, values) -> entries.add(Map.entry(name, values)));
        entries.sort((left, right) -> String.CASE_INSENSITIVE_ORDER.compare(left.getKey(), right.getKey()));
        gen.writeStartObject();
        for (Map.Entry<String, List<String>> entry : entries) {
            gen.writeArrayFieldStart(entry.getKey());
            for (String value : entry.getValue()) {
                gen.writeString(value);
            }
            gen.writeEndArray();
        }
        gen.writeEndObject();
    }
}
