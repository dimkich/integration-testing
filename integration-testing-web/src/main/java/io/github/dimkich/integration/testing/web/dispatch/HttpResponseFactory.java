package io.github.dimkich.integration.testing.web.dispatch;

import io.github.dimkich.integration.testing.web.stub.WebStubResponse;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;

/**
 * Builds a Netty HTTP response from a stub declaration. The object is stateless and performs no
 * I/O.
 */
public class HttpResponseFactory {

    /**
     * Creates a full HTTP response from a stub declaration.
     *
     * @param stub      configured response
     * @param body      encoded body, wrapped without copying
     * @param keepAlive whether the connection should stay open
     * @return ready-to-send response
     */
    public FullHttpResponse create(WebStubResponse stub, ByteBuffer body, boolean keepAlive) {
        int length = body == null ? 0 : body.remaining();
        FullHttpResponse response = newResponse(HttpResponseStatus.valueOf(stub.getEffectiveStatus()), body);
        applyHeaders(response, stub.getHeaders());
        finalizeResponse(response, length, keepAlive);
        return response;
    }

    /**
     * Creates a full HTTP response for the given status.
     *
     * @param status    HTTP status
     * @param body      encoded body
     * @param keepAlive whether the connection should stay open
     * @return ready-to-send response
     */
    public FullHttpResponse create(HttpResponseStatus status, byte[] body, boolean keepAlive) {
        FullHttpResponse response = newResponse(status, body);
        finalizeResponse(response, body.length, keepAlive);
        return response;
    }

    private FullHttpResponse newResponse(HttpResponseStatus status, byte[] body) {
        return new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status, Unpooled.wrappedBuffer(body));
    }

    private FullHttpResponse newResponse(HttpResponseStatus status, ByteBuffer body) {
        return new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status,
                body == null ? Unpooled.EMPTY_BUFFER : Unpooled.wrappedBuffer(body));
    }

    private void applyHeaders(FullHttpResponse response, Map<String, List<String>> configured) {
        if (configured == null) {
            return;
        }
        for (Map.Entry<String, List<String>> entry : configured.entrySet()) {
            for (String value : entry.getValue()) {
                response.headers().add(entry.getKey(), value);
            }
        }
    }

    private void finalizeResponse(FullHttpResponse response, int length, boolean keepAlive) {
        response.headers().remove(HttpHeaderNames.CONTENT_LENGTH);
        response.headers().remove(HttpHeaderNames.TRANSFER_ENCODING);
        HttpUtil.setContentLength(response, length);
        HttpUtil.setKeepAlive(response, keepAlive);
    }
}
