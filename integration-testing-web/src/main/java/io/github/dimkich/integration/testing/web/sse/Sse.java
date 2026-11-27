package io.github.dimkich.integration.testing.web.sse;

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
 * Server-Sent Event. The message is used in both directions: the test sends it into the
 * system under test through the mock server, and captures the same type from an SSE
 * subscription to the system under test.
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Sse extends AbstractMessage implements StreamingMessage {
    @JacksonXmlProperty(isAttribute = true)
    private String url;

    private String event;

    private String id;

    private Object data;

    private String comment;

    /**
     * SSE events are not filtered as echoes: the framework writes events only to the SUT and
     * never captures its own outbound writes.
     *
     * @return {@code null}
     */
    @Override
    @JsonIgnore
    public Object identity() {
        return null;
    }
}
