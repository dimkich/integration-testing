package io.github.dimkich.integration.testing.web.config;

import java.time.Duration;

/**
 * Immutable client settings shared by all test HTTP clients of the context.
 *
 * @param requestTimeout     timeout of an ordinary HTTP request
 * @param connectTimeout     timeout of an SSE subscription or a WebSocket handshake
 * @param firstFrameTimeout  maximum wait for a WebSocket connection to become ready after the handshake
 * @param deliveryTimeout    maximum wait for tracked events and frames written by the system under
 *                           test and for handling of frames sent by the client
 * @param awaitHandledFrames whether to wait until the application has handled every frame sent by the client
 */
public record WebClientSettings(Duration requestTimeout, Duration connectTimeout,
                                Duration firstFrameTimeout, Duration deliveryTimeout,
                                boolean awaitHandledFrames) {
}
