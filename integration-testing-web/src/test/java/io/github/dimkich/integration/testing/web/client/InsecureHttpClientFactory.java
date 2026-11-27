package io.github.dimkich.integration.testing.web.client;

import lombok.experimental.UtilityClass;

import java.net.http.HttpClient;

/**
 * Builder of test HTTP clients that trust self-signed certificates of mock servers. Shared by the
 * HTTP, SSE and WebSocket clients used as the system under test in web module tests.
 */
@UtilityClass
public class InsecureHttpClientFactory {
    public static HttpClient.Builder builder() {
        return HttpClient.newBuilder()
                .sslContext(TrustAllSsl.context())
                .sslParameters(TrustAllSsl.parameters());
    }
}
