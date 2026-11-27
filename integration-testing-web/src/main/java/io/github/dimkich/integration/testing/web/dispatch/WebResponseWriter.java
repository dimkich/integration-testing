package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.web.config.HttpEndpoint;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import io.github.dimkich.integration.testing.web.stub.WebStubResponse;
import io.netty.handler.codec.http.FullHttpResponse;
import lombok.RequiredArgsConstructor;

import java.nio.ByteBuffer;

/**
 * Encodes a configured HTTP response body and hands the result to the response factory and
 * sender.
 */
@RequiredArgsConstructor
public class WebResponseWriter {
    private final WebSerdeResolver serdeResolver;
    private final HttpResponseFactory responseFactory;
    private final HttpResponseSender responseSender;

    /**
     * Writes the configured response for the current request.
     *
     * @param exchange current request
     * @param response configured response
     */
    public void write(WebExchange exchange, WebStubResponse response) {
        boolean keepAlive = exchange.keepAlive();
        FullHttpResponse httpResponse = responseFactory.create(response, body(exchange, response), keepAlive);
        responseSender.send(exchange, httpResponse, keepAlive);
    }

    private ByteBuffer body(WebExchange exchange, WebStubResponse response) {
        Object body = response.getBody();
        if (body == null) {
            return null;
        }
        HttpEndpoint endpoint = exchange.endpoint();
        StandardSerdeProperties serializer = WebSerdeInference.response(exchange,
                endpoint == null ? null : endpoint.response(), response);
        return serdeResolver.toBuffer(serializer, body);
    }
}
