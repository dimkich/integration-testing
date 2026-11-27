package io.github.dimkich.integration.testing.web.sse;

import lombok.experimental.UtilityClass;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Parser of the Server-Sent Events wire format.
 */
@UtilityClass
final class SseReader {
    /**
     * Reads events until the stream ends and passes them to the consumer.
     *
     * @param input    response body
     * @param consumer event consumer
     * @throws IOException when the stream cannot be read
     */
    static void read(InputStream input, Consumer<SseRawEvent> consumer) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        String id = null;
        String event = null;
        StringBuilder comment = null;
        StringBuilder data = null;
        boolean hasData = false;
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty()) {
                if (id != null || event != null || comment != null || hasData) {
                    consumer.accept(new SseRawEvent(id, event, hasData ? data.toString() : null,
                            comment == null ? null : comment.toString()));
                }
                id = null;
                event = null;
                comment = null;
                data = null;
                hasData = false;
                continue;
            }
            if (line.startsWith(":")) {
                String value = line.substring(1);
                if (value.startsWith(" ")) {
                    value = value.substring(1);
                }
                if (comment == null) {
                    comment = new StringBuilder();
                } else {
                    comment.append('\n');
                }
                comment.append(value);
                continue;
            }
            int colon = line.indexOf(':');
            String field = colon < 0 ? line : line.substring(0, colon);
            String value = colon < 0 ? "" : line.substring(colon + 1);
            if (value.startsWith(" ")) {
                value = value.substring(1);
            }
            switch (field) {
                case "id" -> id = value.isEmpty() ? null : value;
                case "event" -> event = value;
                case "data" -> {
                    if (data == null) {
                        data = new StringBuilder();
                    } else {
                        data.append('\n');
                    }
                    data.append(value);
                    hasData = true;
                }
                default -> {
                    // retry and unknown fields are ignored
                }
            }
        }
        if (id != null || event != null || comment != null || hasData) {
            consumer.accept(new SseRawEvent(id, event, hasData ? data.toString() : null,
                    comment == null ? null : comment.toString()));
        }
    }
}
