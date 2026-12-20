package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.format.common.type.TypeParser;
import io.github.dimkich.integration.testing.web.stream.AbstractConnectSetup;

import java.lang.reflect.Type;

/**
 * Applies {@link WebSocketConnect} declarations: opens or closes WebSocket connections as declared
 * by the test and keeps the open connections as state.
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
    protected void closeConnection(String connection) {
        connections.close(connection);
    }

    @Override
    protected boolean isOpen(String connection) {
        return connections.isOpen(connection);
    }

    @Override
    protected void open(WebSocketConnect init, Type dataType) {
        connections.webSocket(init, dataType);
    }
}
