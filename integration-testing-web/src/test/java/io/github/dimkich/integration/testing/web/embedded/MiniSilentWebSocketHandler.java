package io.github.dimkich.integration.testing.web.embedded;

import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Endpoint of the embedded test application that accepts frames and never responds. It covers
 * the client-side response timeout.
 */
public class MiniSilentWebSocketHandler extends TextWebSocketHandler {
}
