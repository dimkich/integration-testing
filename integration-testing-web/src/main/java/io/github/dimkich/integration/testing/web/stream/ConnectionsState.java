package io.github.dimkich.integration.testing.web.stream;

import io.github.dimkich.integration.testing.initialization.TestInitState;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;

/**
 * Accumulated state of nested connection declarations. A declaration with {@code clear} replaces
 * the previously accumulated connections of the enclosing scope; otherwise its connections are
 * appended in declaration order.
 *
 * @param <T> connection declaration type
 */
@Getter
@Setter
@ToString
public class ConnectionsState<T extends AbstractConnectInit> implements TestInitState<ConnectionsState<T>> {
    private boolean clear;
    private List<T> connections = new ArrayList<>();

    @Override
    public ConnectionsState<T> merge(ConnectionsState<T> state) {
        ConnectionsState<T> result = copy();
        if (state.isClear()) {
            result.setClear(true);
            result.setConnections(new ArrayList<>(state.getConnections()));
        } else {
            result.getConnections().addAll(state.getConnections());
        }
        return result;
    }

    @Override
    public ConnectionsState<T> copy() {
        ConnectionsState<T> result = new ConnectionsState<>();
        result.setClear(clear);
        result.setConnections(new ArrayList<>(connections));
        return result;
    }
}
