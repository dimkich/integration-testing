package io.github.dimkich.integration.testing.web.client;

import lombok.experimental.UtilityClass;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Factory of JDK HTTP clients used by the test transports.
 * <p>
 * Every test client owns its {@code HttpClient} on purpose: the SSL context failure test replaces
 * {@code SSLContext.getInstance} while a client is created, so clients must not share one instance.
 * The shared client is used only by test {@code RestTemplate} factories, which are created by
 * different code paths.
 */
@UtilityClass
class JdkHttpClients {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    /**
     * Creates a new HTTP client that trusts the self-signed certificates of embedded test servers.
     *
     * @return new HTTP client
     */
    static HttpClient create() {
        return newHttpClient();
    }

    /**
     * Returns the HTTP client shared by test {@code RestTemplate} factories. The client is
     * immutable and thread-safe.
     *
     * @return shared HTTP client
     */
    static HttpClient shared() {
        return SharedHttpClientHolder.INSTANCE;
    }

    private static HttpClient newHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .sslContext(TrustAllSsl.context())
                .sslParameters(TrustAllSsl.parameters())
                .build();
    }

    private static final class SharedHttpClientHolder {
        private static final HttpClient INSTANCE = newHttpClient();
    }
}
