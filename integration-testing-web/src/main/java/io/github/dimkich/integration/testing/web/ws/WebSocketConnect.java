package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.stream.AbstractConnectInit;

/**
 * Declares a WebSocket connection to the system under test.
 * <p>
 * An ordinary request describes the handshake: the client takes the URL and headers from
 * {@link AbstractConnectInit#getRequest()}. It sends a login or ticket request separately through
 * {@link TestHttpClient} and sends its cookies with the handshake automatically. The library
 * publishes received frames as {@link WebSocketMessage} messages.
 */
public class WebSocketConnect extends AbstractConnectInit {
}
