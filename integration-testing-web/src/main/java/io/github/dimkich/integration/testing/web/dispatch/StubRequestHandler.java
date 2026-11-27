package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.web.stub.WebFaultType;
import io.github.dimkich.integration.testing.web.stub.WebStubCall;
import io.github.dimkich.integration.testing.web.stub.WebStubResponse;
import lombok.RequiredArgsConstructor;

/**
 * Serves a request from the active test stubs.
 */
@RequiredArgsConstructor
public class StubRequestHandler implements WebRequestHandler {
    private final WebStubRegistry stubRegistry;
    private final WebResponseWriter responseWriter;

    @Override
    public boolean handle(WebExchange exchange) {
        WebStubCall stub = stubRegistry.find(exchange);
        if (stub == null) {
            return false;
        }
        WebStubResponse response = stub.nextResponse();
        if (response.hasFault()) {
            writeFault(exchange, response);
        } else {
            responseWriter.write(exchange, response);
        }
        return true;
    }

    private void writeFault(WebExchange exchange, WebStubResponse response) {
        WebFaultType type = response.getFaultType();
        if (type == null) {
            throw new IllegalStateException("Web stub fault type is not specified");
        }
        if (type == WebFaultType.CONNECTION_RESET) {
            exchange.resetConnection();
            return;
        }
        exchange.close();
    }
}
