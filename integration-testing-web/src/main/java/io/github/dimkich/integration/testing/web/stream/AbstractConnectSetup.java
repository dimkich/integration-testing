package io.github.dimkich.integration.testing.web.stream;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import io.github.dimkich.integration.testing.format.common.type.TypeParser;
import io.github.dimkich.integration.testing.initialization.InitSetup;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;

import java.lang.reflect.Type;

/**
 * Applies connection declarations of one streaming transport: closes connections when a case
 * declares {@code clear} and opens the declared connections in order.
 *
 * @param <T> connection declaration type
 */
@RequiredArgsConstructor
public abstract class AbstractConnectSetup<T extends AbstractConnectInit> implements InitSetup<T, ConnectionsState<T>> {
    private final TypeParser typeParser;

    @Override
    public ConnectionsState<T> defaultState() {
        return new ConnectionsState<>();
    }

    @Override
    public ConnectionsState<T> convert(T init) {
        ConnectionsState<T> state = new ConnectionsState<>();
        state.setClear(init.isClear());
        if (init.getRequest() != null) {
            state.getConnections().add(init);
        }
        return state;
    }

    @Override
    public void apply(ConnectionsState<T> oldState, ConnectionsState<T> newState, Test test) {
        StubAnswer.enable(() -> {
            if (newState.isClear()) {
                clearConnections();
            }
            for (T init : newState.getConnections()) {
                Type dataType = StringUtils.hasText(init.getDataType())
                        ? typeParser.parse(init.getDataType()) : null;
                open(init, dataType);
            }
        });
    }

    @Override
    public boolean isStateful() {
        return false;
    }

    /**
     * Closes all connections of the transport.
     */
    protected abstract void clearConnections();

    /**
     * Opens one declared connection.
     *
     * @param init     connection declaration
     * @param dataType type of the captured payload, may be {@code null}
     */
    protected abstract void open(T init, Type dataType);
}
