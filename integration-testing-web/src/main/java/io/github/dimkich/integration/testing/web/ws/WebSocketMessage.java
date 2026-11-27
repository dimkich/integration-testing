package io.github.dimkich.integration.testing.web.ws;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.web.stream.StreamingMessage;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * WebSocket frame. The message is used in both directions: it is sent into the system under
 * test through the mock server or a client connection, and captured from a client connection
 * to the system under test.
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WebSocketMessage extends AbstractMessage implements StreamingMessage {
    @JacksonXmlProperty(isAttribute = true)
    private String url;

    private WebSocketFrameType frameType;

    private Object payload;

    /**
     * Whether the system under test is expected to send a frame in response to this inbound
     * frame. When {@code true}, the wait-completion loop blocks until a frame is received, so a
     * request/response exchange does not race with the test action.
     */
    private Boolean expectResponse;

    /**
     * WebSocket frames are not filtered as echoes: the framework writes frames only to the SUT
     * and never captures its own outbound writes.
     *
     * @return {@code null}
     */
    @Override
    @JsonIgnore
    public Object identity() {
        return null;
    }

    /**
     * Returns the frame type used on the wire. When the test does not declare one, byte arrays and
     * byte buffers are binary and every other payload is text.
     *
     * @return effective frame type
     */
    @JsonIgnore
    public WebSocketFrameType effectiveFrameType() {
        return frameType == null ? WebSocketFrameType.of(payload) : frameType;
    }
}
