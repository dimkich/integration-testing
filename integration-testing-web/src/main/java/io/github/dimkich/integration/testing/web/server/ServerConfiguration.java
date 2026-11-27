package io.github.dimkich.integration.testing.web.server;

import io.github.dimkich.integration.testing.web.config.WebConfiguration;
import io.github.dimkich.integration.testing.web.config.WebEndpointIndex;
import io.github.dimkich.integration.testing.web.config.WebProperties;

import java.util.function.Supplier;

/**
 * Late-bound configuration of one embedded server.
 * <p>
 * Servers start before ordinary Spring singletons and therefore before {@link WebConfiguration}
 * is built. Every value is resolved on first use and cached; while the configuration is not
 * available yet, the call is retried on the next access.
 */
final class ServerConfiguration {
    private static final int DEFAULT_MAX_CONTENT_LENGTH =
            Math.toIntExact(WebProperties.DEFAULT_MAX_CONTENT_LENGTH.toBytes());

    private final String serverName;
    private final Supplier<WebConfiguration> configuration;
    private final Lazy<WebEndpointIndex> endpoints = new Lazy<>();
    private final Lazy<Integer> maxContentLength = new Lazy<>();

    ServerConfiguration(String serverName, Supplier<WebConfiguration> configuration) {
        this.serverName = serverName;
        this.configuration = configuration;
    }

    /**
     * Returns the endpoint index of the server, or an empty index while the configuration is not
     * bound yet.
     *
     * @return endpoint index
     */
    WebEndpointIndex endpoints() {
        WebEndpointIndex index = endpoints.get(() -> {
            WebConfiguration all = configuration.get();
            return all == null ? null : WebEndpointIndex.of(all.server(serverName));
        });
        return index == null ? WebEndpointIndex.empty() : index;
    }

    /**
     * Returns the maximum request body size of the server.
     *
     * @return maximum request body size in bytes
     */
    int maxContentLength() {
        Integer value = maxContentLength.get(() -> {
            WebConfiguration all = configuration.get();
            return all == null ? null : Math.toIntExact(all.maxContentLength().toBytes());
        });
        return value == null ? DEFAULT_MAX_CONTENT_LENGTH : value;
    }

    /**
     * Lazily computes a value and caches the first non-{@code null} result.
     *
     * @param <T> value type
     */
    private static final class Lazy<T> {
        private volatile T value;

        T get(Supplier<T> supplier) {
            T current = value;
            if (current != null) {
                return current;
            }
            synchronized (this) {
                if (value == null) {
                    T computed = supplier.get();
                    if (computed != null) {
                        value = computed;
                    }
                    return computed;
                }
                return value;
            }
        }
    }
}
