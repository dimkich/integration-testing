package io.github.dimkich.integration.testing.web.client;

import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.net.URI;
import java.util.function.Supplier;

/**
 * Transport for the {@code MOCK} web environment. Requests are dispatched through {@link MockMvc}
 * without a real socket; multipart bodies are handled by {@link MockMvcClientHttpRequestMultipartFactory}.
 */
final class MockMvcHttpTransport implements HttpTransport {
    private final Supplier<MockMvc> mockMvc;

    private volatile ClientHttpRequestFactory requestFactory;

    MockMvcHttpTransport(Supplier<MockMvc> mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Override
    public RawHttpResponse send(URI uri, HttpMethod method, HttpHeaders headers, byte[] body) {
        try {
            ClientHttpRequest request = requestFactory().createRequest(uri, method);
            BootHttpHeaders.copy(headers, request.getHeaders());
            if (body != null) {
                request.getBody().write(body);
            }
            try (ClientHttpResponse response = request.execute()) {
                HttpStatusCode status = response.getStatusCode();
                HttpHeaders responseHeaders = response.getHeaders();
                byte[] responseBody = StreamUtils.copyToByteArray(response.getBody());
                return new RawHttpResponse(status, response.getStatusText(), responseHeaders, responseBody);
            }
        } catch (IOException e) {
            throw new IllegalStateException("MockMvc request to " + uri + " failed", e);
        }
    }

    private ClientHttpRequestFactory requestFactory() {
        ClientHttpRequestFactory factory = requestFactory;
        if (factory == null) {
            MockMvc mvc = mockMvc.get();
            if (mvc == null) {
                throw new IllegalStateException(
                        "MockMvc bean is required in the MOCK web environment; add @AutoConfigureMockMvc");
            }
            factory = new MockMvcClientHttpRequestMultipartFactory(mvc);
            requestFactory = factory;
        }
        return factory;
    }
}
