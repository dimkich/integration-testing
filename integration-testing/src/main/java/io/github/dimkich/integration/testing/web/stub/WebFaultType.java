package io.github.dimkich.integration.testing.web.stub;

/**
 * An artificial network failure that a web stub produces instead of an HTTP response.
 */
public enum WebFaultType {
    /**
     * Reset the TCP connection immediately, emulating a network error.
     */
    CONNECTION_RESET,
    /**
     * Close the connection without sending any HTTP response bytes.
     */
    DROP_CONNECTION
}
