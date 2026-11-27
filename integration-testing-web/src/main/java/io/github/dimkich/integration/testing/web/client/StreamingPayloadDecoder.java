package io.github.dimkich.integration.testing.web.client;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.message.ExceptionDto;

import java.lang.reflect.Type;

/**
 * Decoder of SSE event data and WebSocket frame payloads.
 * <p>
 * A payload that cannot be converted is returned unchanged together with the decoding error, so a
 * test can still compare the raw wire value and inspect the failure. When no target type is
 * declared, the payload is returned as is.
 */
public final class StreamingPayloadDecoder {
    private final ObjectMapper objectMapper;
    private final JavaType dataType;

    private StreamingPayloadDecoder(ObjectMapper objectMapper, JavaType dataType) {
        this.objectMapper = objectMapper;
        this.dataType = dataType;
    }

    /**
     * Creates a decoder for the given payload type.
     *
     * @param objectMapper mapper used by the client
     * @param dataType     declared payload type, may be {@code null}
     * @return payload decoder
     */
    public static StreamingPayloadDecoder of(ObjectMapper objectMapper, Type dataType) {
        return new StreamingPayloadDecoder(objectMapper,
                dataType == null ? null : objectMapper.constructType(dataType));
    }

    /**
     * Decodes a text or binary payload.
     *
     * @param payload raw payload
     * @return decoded payload, or the raw value and the decoding error
     */
    public Decoded decode(Object payload) {
        if (dataType == null) {
            return new Decoded(payload, null);
        }
        try {
            Object value = payload instanceof byte[] bytes
                    ? objectMapper.readValue(bytes, dataType)
                    : objectMapper.readValue((String) payload, dataType);
            return new Decoded(value, null);
        } catch (Exception e) {
            return new Decoded(payload, new ExceptionDto(e));
        }
    }

    /**
     * Result of payload decoding.
     *
     * @param payload   decoded value, or the raw payload when decoding failed
     * @param exception decoding error, or {@code null} when the payload was decoded
     */
    public record Decoded(Object payload, ExceptionDto exception) {
    }
}
