package io.github.dimkich.integration.testing.web.client;

import org.springframework.test.web.servlet.MockMvc;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * HTTP and streaming transports of one test client.
 * <p>
 * The value object hides which implementation the current web environment uses. Test clients
 * receive ready transports instead of selecting a concrete implementation themselves, so the
 * client does not change when another transport appears.
 */
public final class ClientTransports {
    private final HttpTransport http;
    private final StreamingTransport streaming;

    private ClientTransports(HttpTransport http, StreamingTransport streaming) {
        this.http = http;
        this.streaming = streaming;
    }

    /**
     * Creates transports of an embedded servlet environment. Both transports share one JDK HTTP
     * client, so cookies and TLS settings are common to all calls of the test client.
     *
     * @param requestTimeout timeout of an ordinary HTTP request
     * @return embedded transports
     */
    public static ClientTransports embedded(Duration requestTimeout) {
        HttpClient httpClient = JdkHttpClients.create();
        return new ClientTransports(new JdkHttpTransport(httpClient, requestTimeout),
                new JdkStreamingTransport(httpClient));
    }

    /**
     * Creates transports of the {@code MOCK} web environment. Requests are dispatched through
     * {@link MockMvc}; streaming is unavailable.
     *
     * @param mockMvc supplier of the test {@code MockMvc}
     * @return mock transports
     */
    public static ClientTransports mockMvc(Supplier<MockMvc> mockMvc) {
        return new ClientTransports(new MockMvcHttpTransport(mockMvc), StreamingTransport.unavailable());
    }

    HttpTransport http() {
        return http;
    }

    StreamingTransport streaming() {
        return streaming;
    }
}
