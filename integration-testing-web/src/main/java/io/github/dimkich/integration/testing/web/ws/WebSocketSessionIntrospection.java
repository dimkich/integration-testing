package io.github.dimkich.integration.testing.web.ws;

import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsSessionKey;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the state of a Spring {@code WebSocketSession} without a compile-time dependency on
 * {@code spring-websocket}. Methods and class checks are cached per implementation class, because
 * instrumentation calls them for every frame and every established connection.
 * <p>
 * The test connection key is read from the handshake headers and cached per session instance: the
 * key never changes for a session, while reading it requires a reflective call and a scan of the
 * headers. The cache keeps sessions weakly and compares them by identity, so it neither prevents
 * garbage collection nor confuses two sessions of the same type.
 */
@Slf4j
@UtilityClass
final class WebSocketSessionIntrospection {
    private static final String WEB_SOCKET_SESSION = "org.springframework.web.socket.WebSocketSession";
    private static final String SESSION_DECORATOR =
            "org.springframework.web.socket.handler.WebSocketSessionDecorator";

    private static final ClassValue<Method> GET_HANDSHAKE_HEADERS = method("getHandshakeHeaders");
    private static final ClassValue<Method> IS_OPEN = method("isOpen");
    private static final ClassValue<Boolean> DECORATOR = new ClassValue<>() {
        @Override
        protected Boolean computeValue(@NonNull Class<?> type) {
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                if (SESSION_DECORATOR.equals(current.getName())) {
                    return true;
                }
            }
            return false;
        }
    };
    private static final WeakIdentityMap KEYS = new WeakIdentityMap();

    /**
     * Returns the test connection key of a session.
     *
     * @param session WebSocket session
     * @return session key, or {@code null} when the session is not a test connection
     */
    static WsSessionKey key(Object session) {
        WsSessionKey cached = KEYS.get(session);
        if (cached != null) {
            return cached;
        }
        WsSessionKey key = readKey(session);
        if (key != null) {
            KEYS.put(session, key);
        }
        return key;
    }

    /**
     * Checks whether a session is still open.
     *
     * @param session WebSocket session
     * @return {@code true} when the session reports that it is open, or {@code null} when the
     *         state cannot be read
     */
    static Boolean isOpen(Object session) {
        Method isOpen = IS_OPEN.get(session.getClass());
        if (isOpen == null) {
            return null;
        }
        try {
            return Boolean.TRUE.equals(isOpen.invoke(session));
        } catch (ReflectiveOperationException | RuntimeException e) {
            log.debug("Failed to read the state of a WebSocket session", e);
            return null;
        }
    }

    /**
     * Checks whether the target is a Spring WebSocket session decorator. Decorators delegate to
     * the wrapped session, so counting both would count one frame twice.
     *
     * @param target session or session decorator
     * @return {@code true} when the target is a decorator
     */
    static boolean isDecorator(Object target) {
        return DECORATOR.get(target.getClass());
    }

    private static WsSessionKey readKey(Object session) {
        Method getHandshakeHeaders = GET_HANDSHAKE_HEADERS.get(session.getClass());
        if (getHandshakeHeaders == null) {
            return null;
        }
        try {
            Object headers = getHandshakeHeaders.invoke(session);
            // Spring Framework 7 no longer implements Map in HttpHeaders, so the values are read
            // through the cross-version helper instead of a Map cast.
            List<String> values = headers instanceof HttpHeaders httpHeaders
                    ? BootHttpHeaders.values(httpHeaders, WebDelivery.WS_SESSION_HEADER)
                    : mapValues(headers);
            if (!values.isEmpty() && !values.get(0).isEmpty()) {
                return new WsSessionKey(values.get(0));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            log.debug("Failed to read the handshake headers of a WebSocket session", e);
        }
        return null;
    }

    private static List<String> mapValues(Object headers) {
        if (!(headers instanceof Map<?, ?> values)) {
            return List.of();
        }
        Object raw = values.get(WebDelivery.WS_SESSION_HEADER);
        if (raw instanceof List<?> list) {
            return list.stream().filter(String.class::isInstance).map(String.class::cast).toList();
        }
        return raw instanceof String value ? List.of(value) : List.of();
    }

    private static ClassValue<Method> method(String name) {
        return new ClassValue<>() {
            @Override
            protected Method computeValue(@NonNull Class<?> type) {
                try {
                    return Class.forName(WEB_SOCKET_SESSION, false, type.getClassLoader()).getMethod(name);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    log.debug("Failed to resolve WebSocketSession.{}", name, e);
                    return null;
                }
            }
        };
    }

    /**
     * Map with identity semantics and weak keys. The cached value must not keep a closed session
     * alive, and two sessions are equal only when they are the same instance.
     */
    private static final class WeakIdentityMap {
        private final ReferenceQueue<Object> queue = new ReferenceQueue<>();
        private final Map<Key, WsSessionKey> keys = new HashMap<>();

        synchronized WsSessionKey get(Object session) {
            expunge();
            return keys.get(new Key(session));
        }

        synchronized void put(Object session, WsSessionKey key) {
            expunge();
            keys.put(new Key(session, queue), key);
        }

        private void expunge() {
            Reference<?> reference;
            while ((reference = queue.poll()) != null) {
                // The queue receives only keys of this map, so the cast cannot fail.
                keys.remove((Key) reference);
            }
        }
    }

    private static final class Key extends WeakReference<Object> {
        private final int hash;

        private Key(Object session) {
            this(session, null);
        }

        private Key(Object session, ReferenceQueue<Object> queue) {
            super(session, queue);
            this.hash = System.identityHashCode(session);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Key key)) {
                return false;
            }
            Object session = get();
            return session != null && session == key.get();
        }
    }
}
