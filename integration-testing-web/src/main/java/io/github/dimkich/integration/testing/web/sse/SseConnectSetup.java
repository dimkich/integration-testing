package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.format.common.type.TypeParser;
import io.github.dimkich.integration.testing.web.stream.AbstractConnectSetup;

import java.lang.reflect.Type;

/**
 * Applies {@link SseConnect} declarations: opens or closes SSE subscriptions as declared by the
 * test and keeps the open subscriptions as state.
 */
public class SseConnectSetup extends AbstractConnectSetup<SseConnect> {
    private final SseConnections connections;

    public SseConnectSetup(SseConnections connections, TypeParser typeParser) {
        super(typeParser);
        this.connections = connections;
    }

    @Override
    public Class<SseConnect> getTestCaseInitClass() {
        return SseConnect.class;
    }

    @Override
    protected void clearConnections() {
        connections.clearSse();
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
    protected void open(SseConnect init, Type dataType) {
        connections.sse(init, dataType);
    }
}
