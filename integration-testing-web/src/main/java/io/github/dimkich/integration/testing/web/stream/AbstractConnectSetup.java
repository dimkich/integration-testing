package io.github.dimkich.integration.testing.web.stream;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import io.github.dimkich.integration.testing.format.common.type.TypeParser;
import io.github.dimkich.integration.testing.initialization.InitSetup;
import io.github.dimkich.integration.testing.web.client.StreamingSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;

import java.lang.reflect.Type;
import java.util.Map;

/**
 * Applies connection declarations of one streaming transport. The accumulated state is the set of
 * open connections by name: declarations with a request open or replace connections, a named
 * declaration without a request closes that connection, and an empty declaration closes all
 * connections of the transport.
 *
 * @param <T> connection declaration type
 */
@RequiredArgsConstructor
public abstract class AbstractConnectSetup<T extends AbstractConnectInit> extends InitSetup<T, ConnectionsState<T>> {
    private final TypeParser typeParser;

    @Override
    public ConnectionsState<T> defaultState() {
        return new ConnectionsState<>();
    }

    @Override
    public ConnectionsState<T> convert(T init) {
        ConnectionsState<T> state = new ConnectionsState<>();
        if (init.getRequest() != null) {
            state.getConnections().put(StreamingSupport.connectionName(init.getConnection()), init);
        } else if (StringUtils.hasText(init.getConnection())) {
            state.getConnections().put(StreamingSupport.connectionName(init.getConnection()), null);
        }
        return state;
    }

    @Override
    public void apply(ConnectionsState<T> oldState, ConnectionsState<T> newState, Test test) {
        Map<String, T> previous = oldState == null ? Map.of() : oldState.getConnections();
        Map<String, T> target = newState.getConnections();
        if (target.isEmpty()) {
            if (!previous.isEmpty()) {
                clearConnections();
            }
            return;
        }
        StubAnswer.enable(() -> {
            previous.keySet().stream()
                    .filter(name -> !target.containsKey(name))
                    .forEach(this::closeConnection);
            boolean continuationPart = test.getScope() == Test.Scope.TestPart && !test.isFirstLeaf();
            target.forEach((name, init) -> {
                if (init == null) {
                    return;
                }
                if (previous.get(name) == init && (continuationPart || isOpen(name))) {
                    return;
                }
                Type dataType = StringUtils.hasText(init.getDataType())
                        ? typeParser.parse(init.getDataType()) : null;
                open(init, dataType);
            });
        });
    }

    /**
     * Closes all connections of the transport.
     */
    protected abstract void clearConnections();

    /**
     * Closes one connection of the transport by name.
     *
     * @param connection connection name
     */
    protected abstract void closeConnection(String connection);

    /**
     * Checks whether the named connection of the transport is open.
     *
     * @param connection connection name
     * @return {@code true} when the connection is open
     */
    protected abstract boolean isOpen(String connection);

    /**
     * Opens one declared connection.
     *
     * @param init     connection declaration
     * @param dataType type of the captured payload, may be {@code null}
     */
    protected abstract void open(T init, Type dataType);
}
