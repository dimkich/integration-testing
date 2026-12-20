package io.github.dimkich.integration.testing.web.stream;

import io.github.dimkich.integration.testing.initialization.TestInitState;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.LinkedHashMap;

/**
 * Accumulated state of nested connection declarations: open connections by normalized name.
 * <p>
 * A declaration with a request adds or replaces the named connection. A declaration without a
 * request stores a {@code null} marker for a named connection, which removes it on merge, or an
 * empty map, which clears all previously accumulated connections on merge. The merged state never
 * contains {@code null} values.
 *
 * @param <T> connection declaration type
 */
@Getter
@Setter
@ToString
public class ConnectionsState<T extends AbstractConnectInit> implements TestInitState<ConnectionsState<T>> {
    private LinkedHashMap<String, T> connections = new LinkedHashMap<>();

    @Override
    public ConnectionsState<T> merge(ConnectionsState<T> state) {
        ConnectionsState<T> result = copy();
        if (state.getConnections().isEmpty()) {
            result.getConnections().clear();
            return result;
        }
        state.getConnections().forEach((name, init) -> {
            if (init == null) {
                result.getConnections().remove(name);
            } else {
                result.getConnections().put(name, init);
            }
        });
        return result;
    }

    @Override
    public ConnectionsState<T> copy() {
        ConnectionsState<T> result = new ConnectionsState<>();
        result.setConnections(new LinkedHashMap<>(connections));
        return result;
    }
}
