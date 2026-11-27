package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.message.ExceptionDto;
import io.github.dimkich.integration.testing.message.TestMessages;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.dimkich.integration.testing.web.config.WebSocketProperties;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import io.github.dimkich.integration.testing.web.server.WebServerContext;
import io.github.dimkich.integration.testing.web.stream.ChannelSessionRegistry;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.ContinuationWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PongWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Captures WebSocket frames sent by the system under test and forwards them to the common
 * message bus.
 */
@Slf4j
@RequiredArgsConstructor
public class WebSocketFrameHandler extends SimpleChannelInboundHandler<WebSocketFrame> {
    public static final String NAME = "webSocketFrameHandler";

    private final WebServerContext server;
    private final String url;
    private final ChannelSessionRegistry sessions;
    private final WebSerdeResolver serdeResolver;
    private final TestMessages testMessages;

    private final ByteArrayOutputStream fragments = new ByteArrayOutputStream();
    private WebSocketFrameType fragmentsType;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, WebSocketFrame frame) {
        server.requestStarted();
        try {
            if (frame instanceof PingWebSocketFrame ping) {
                ctx.writeAndFlush(new PongWebSocketFrame(ping.content().retain()));
                return;
            }
            if (frame instanceof CloseWebSocketFrame) {
                resetFragments();
                sessions.unregister(server.getName(), url, ctx.channel());
                ctx.close();
                return;
            }
            if (frame instanceof PongWebSocketFrame) {
                return;
            }
            if (frame instanceof TextWebSocketFrame text) {
                appendFragment(text.content(), WebSocketFrameType.TEXT, text.isFinalFragment());
                return;
            }
            if (frame instanceof BinaryWebSocketFrame binary) {
                appendFragment(binary.content(), WebSocketFrameType.BINARY, binary.isFinalFragment());
                return;
            }
            if (frame instanceof ContinuationWebSocketFrame continuation) {
                appendFragment(continuation.content(), null, continuation.isFinalFragment());
                return;
            }
            log.debug("Unsupported WebSocket frame on [{}]: {}", url, frame.getClass().getSimpleName());
        } finally {
            server.requestFinished();
        }
    }

    private void appendFragment(ByteBuf content, WebSocketFrameType startFrameType, boolean finalFragment) {
        if (startFrameType != null) {
            fragmentsType = startFrameType;
        } else if (fragmentsType == null) {
            fragmentsType = WebSocketFrameType.BINARY;
        }
        if (finalFragment && fragments.size() == 0) {
            WebSocketFrameType frameType = fragmentsType;
            resetFragments();
            capture(content, frameType);
            return;
        }
        byte[] bytes = ByteBufUtil.getBytes(content);
        fragments.write(bytes, 0, bytes.length);
        if (!finalFragment) {
            return;
        }
        WebSocketFrameType frameType = fragmentsType;
        byte[] payload = fragments.toByteArray();
        resetFragments();
        capture(payload, frameType);
    }

    private void resetFragments() {
        fragments.reset();
        fragmentsType = null;
    }

    private void capture(ByteBuf content, WebSocketFrameType frameType) {
        capture(content.nioBuffer(), frameType);
    }

    private void capture(byte[] raw, WebSocketFrameType frameType) {
        capture(ByteBuffer.wrap(raw), frameType);
    }

    private void capture(ByteBuffer body, WebSocketFrameType frameType) {
        WebSocketProperties properties = server.getEndpoints().webSocket(url);
        WebSocketMessage record = new WebSocketMessage();
        record.setConnection(server.getName());
        record.setUrl(url);
        record.setFrameType(frameType);
        try {
            StandardSerdeProperties deserializer = properties == null ? null : properties.getRequest();
            if (deserializer == null) {
                record.setPayload(rawPayload(toBytes(body), frameType));
                record.setException(new ExceptionDto(new IllegalStateException(
                        "No WebSocket deserializer configured for " + url)));
            } else {
                record.setPayload(serdeResolver.deserialize(deserializer, body.duplicate(), target(deserializer)));
            }
        } catch (RuntimeException e) {
            log.warn("Failed to deserialize WebSocket frame on [{}]", url, e);
            record.setPayload(rawPayload(toBytes(body), frameType));
            record.setException(new ExceptionDto(e));
        }
        testMessages.putMessage(record, true);
    }

    private static byte[] toBytes(ByteBuffer body) {
        ByteBuffer copy = body.duplicate();
        byte[] bytes = new byte[copy.remaining()];
        copy.get(bytes);
        return bytes;
    }

    private Object rawPayload(byte[] raw, WebSocketFrameType frameType) {
        return frameType == WebSocketFrameType.TEXT ? new String(raw, StandardCharsets.UTF_8) : raw;
    }

    private Type target(StandardSerdeProperties properties) {
        Type type = properties.getTargetClass();
        return type == null ? Object.class : type;
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        resetFragments();
        sessions.unregister(server.getName(), url, ctx.channel());
        ctx.fireChannelInactive();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.warn("WebSocket error on [{}]", url, cause);
        resetFragments();
        sessions.unregister(server.getName(), url, ctx.channel());
        ctx.close();
    }
}
