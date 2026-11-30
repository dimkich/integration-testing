package io.github.dimkich.integration.testing.web.stream;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.initialization.TestInit;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.springframework.http.RequestEntity;

import java.time.Duration;

/**
 * Common declaration of a streaming connection to the system under test: an SSE subscription or
 * a WebSocket connection. The connection is described by an ordinary request, so headers, cookies
 * and authorization are handled exactly like for HTTP calls.
 * <p>
 * Concrete declarations differ only in the transport:
 * {@link io.github.dimkich.integration.testing.web.sse.SseConnect} opens a subscription,
 * {@link io.github.dimkich.integration.testing.web.ws.WebSocketConnect} opens a WebSocket
 * connection. A declaration without a {@link #getRequest() request} does not open a connection; it
 * only applies the {@code clear} flag, so it closes connections of its transport when
 * {@code clear} is set.
 */
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public abstract class AbstractConnectInit extends TestInit {
    /**
     * Name of the client connection, {@code default} when empty. The name is written into the
     * {@code connection} attribute of captured messages and must not clash with names of mock
     * servers.
     */
    @ToString.Include
    private String connection;

    /**
     * Name of the test HTTP client that opens the connection, for example {@code testHttpClient}.
     * <p>
     * The value is the bean name declared by
     * {@code @EnableTestWeb.HttpClient(beanName = "...")}. It can be omitted when the test
     * declares a single client.
     */
    @ToString.Include
    private String client;

    /**
     * Connection request. When {@code null}, the element does not open a connection and only
     * applies the {@code clear} flag.
     */
    @ToString.Include
    private RequestEntity<Object> request;

    /**
     * Name of the payload type, for example {@code ChatMessage}. When empty, SSE data stays a
     * string and WebSocket frames stay a string or {@code byte[]}. The name is resolved against
     * the registered test types, so simple class names are accepted.
     */
    @ToString.Include
    private String dataType;

    /**
     * Timeout of opening this connection: the wait for SSE response headers or for the WebSocket
     * handshake. For a WebSocket connection the same value also bounds sending a frame.
     * <p>
     * When empty, the client-wide {@code integration.testing.web.client.connect-timeout} is used.
     * The value is an ISO-8601 duration, for example {@code PT1S} or {@code PT30S}.
     * <p>
     * XML Example:
     * <pre>{@code
     * <init type="WebSocketConnect" clear="false">
     *     <connectTimeout>PT1S</connectTimeout>
     *     <connection>slow-ws</connection>
     *     <request>...</request>
     * </init>
     * }</pre>
     */
    @ToString.Include
    private Duration connectTimeout;

    /**
     * Closes all connections of the transport before opening this one.
     */
    @ToString.Include
    @JacksonXmlProperty(isAttribute = true)
    private boolean clear;
}
