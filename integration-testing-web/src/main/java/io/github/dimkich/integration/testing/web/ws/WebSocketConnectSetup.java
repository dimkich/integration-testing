package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.format.common.type.TypeParser;
import io.github.dimkich.integration.testing.web.stream.AbstractConnectSetup;

import java.lang.reflect.Type;

/**
 * Applies {@link WebSocketConnect} declarations: opens connections before a test and closes them
 * when a case declares {@code clear}.
 */
public class WebSocketConnectSetup extends AbstractConnectSetup<WebSocketConnect> {
    private final WebSocketConnections connections;

    public WebSocketConnectSetup(WebSocketConnections connections, TypeParser typeParser) {
        super(typeParser);
        this.connections = connections;
    }

    @Override
    public Class<WebSocketConnect> getTestCaseInitClass() {
        return WebSocketConnect.class;
    }

    @Override
    protected void clearConnections() {
        connections.clearWebSockets();
    }

    @Override
    protected void open(WebSocketConnect init, Type dataType) {
        connections.webSocket(init, dataType);
    }
}
