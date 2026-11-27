package io.github.dimkich.integration.testing.web.stream;

/**
 * A streaming message addressed to an endpoint by connection name and URL. SSE and WebSocket
 * messages implement it in addition to {@code AbstractMessage}, which supplies the connection.
 */
public interface StreamingMessage {
    /**
     * Returns the endpoint path of the message.
     *
     * @return endpoint URL
     */
    String getUrl();
}
