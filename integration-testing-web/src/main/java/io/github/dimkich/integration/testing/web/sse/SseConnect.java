package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.web.stream.AbstractConnectInit;

/**
 * Declares an SSE subscription to the system under test.
 * <p>
 * The subscription is an ordinary GET request described by
 * {@link AbstractConnectInit#getRequest()}. Received events are published as {@link Sse} messages
 * and are asserted with {@code outboundMessage} elements.
 */
public class SseConnect extends AbstractConnectInit {
}
