package io.github.dimkich.integration.testing.web.sse;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

import java.lang.reflect.Field;
import java.util.Set;

/**
 * Extracts the event id from a Spring {@code SseEmitter.SseEventBuilder}.
 * <p>
 * {@code SseEmitter.send} converts the builder into transport chunks before writing them, but
 * keeps the chunks in the builder until the call returns. The id is stored as an {@code id:...}
 * line inside one of those chunks, so it can be read without changing the event.
 */
@Slf4j
@UtilityClass
final class SseEmitterEventId {
    private static volatile Field dataToSend;
    private static volatile boolean extractionFailed;

    /**
     * Returns the id of the event described by the builder.
     *
     * @param builder event builder
     * @return event id, or {@code null} when the event has no id or the builder cannot be read
     */
    static String extract(Object builder) {
        if (extractionFailed) {
            return null;
        }
        try {
            Field field = dataToSend;
            if (field == null) {
                field = builder.getClass().getDeclaredField("dataToSend");
                field.setAccessible(true);
                dataToSend = field;
            }
            if (!(field.get(builder) instanceof Set<?> chunks)) {
                return null;
            }
            for (Object chunk : chunks) {
                if (chunk instanceof ResponseBodyEmitter.DataWithMediaType data
                        && data.getData() instanceof String text) {
                    String id = parseId(text);
                    if (id != null) {
                        return id;
                    }
                }
            }
        } catch (NoSuchFieldException e) {
            extractionFailed = true;
            log.warn("Spring SseEmitter internals changed: cannot read event ids, "
                    + "SSE delivery waiting is disabled", e);
        } catch (Throwable e) {
            log.debug("Failed to read an SSE event id", e);
        }
        return null;
    }

    private static String parseId(String chunk) {
        for (String line : chunk.split("\n", -1)) {
            if (!line.startsWith("id:")) {
                continue;
            }
            String id = line.substring(3);
            if (id.startsWith(" ")) {
                id = id.substring(1);
            }
            if (!id.isEmpty()) {
                return id;
            }
        }
        return null;
    }
}
