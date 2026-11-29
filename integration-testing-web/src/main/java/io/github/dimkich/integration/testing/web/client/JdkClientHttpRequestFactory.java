package io.github.dimkich.integration.testing.web.client;

import lombok.Getter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.lang.NonNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * {@link ClientHttpRequestFactory} based on {@code java.net.http.HttpClient}. Unlike the default
 * {@code SimpleClientHttpRequestFactory}, it supports every HTTP method including {@code PATCH},
 * and it needs no HTTP client library on the application classpath.
 * <p>
 * Requests and responses are buffered in memory: the factory is intended for tests, not for large
 * payloads. Transport headers such as {@code Content-Length} are ignored, because the JDK client
 * manages them itself.
 */
public class JdkClientHttpRequestFactory implements ClientHttpRequestFactory {
    private final HttpClient httpClient;
    private final Duration requestTimeout;

    /**
     * Creates a factory with the shared test HTTP client.
     */
    public JdkClientHttpRequestFactory() {
        this(JdkHttpClients.shared(), null);
    }

    /**
     * Creates a factory with an explicit HTTP client and request timeout.
     *
     * @param httpClient     client used to send requests
     * @param requestTimeout request timeout, or {@code null} for no timeout
     */
    public JdkClientHttpRequestFactory(HttpClient httpClient, Duration requestTimeout) {
        this.httpClient = httpClient;
        this.requestTimeout = requestTimeout;
    }

    @Override
    @NonNull
    public ClientHttpRequest createRequest(@NonNull URI uri, @NonNull HttpMethod httpMethod) {
        return new JdkClientHttpRequest(uri, httpMethod, httpClient, requestTimeout);
    }

    private static final class JdkClientHttpRequest implements ClientHttpRequest {
        private final URI uri;
        private final HttpMethod method;
        private final HttpClient httpClient;
        private final Duration requestTimeout;
        private final HttpHeaders headers = new HttpHeaders();
        @Getter
        private final Map<String, Object> attributes = new HashMap<>();
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        private JdkClientHttpRequest(URI uri, HttpMethod method, HttpClient httpClient,
                                     Duration requestTimeout) {
            this.uri = uri;
            this.method = method;
            this.httpClient = httpClient;
            this.requestTimeout = requestTimeout;
        }

        @Override
        @NonNull
        public HttpMethod getMethod() {
            return method;
        }

        @Override
        @NonNull
        public URI getURI() {
            return uri;
        }

        @Override
        @NonNull
        public HttpHeaders getHeaders() {
            return headers;
        }

        @Override
        @NonNull
        public OutputStream getBody() {
            return body;
        }

        @Override
        @NonNull
        public ClientHttpResponse execute() throws IOException {
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri);
            if (requestTimeout != null) {
                builder.timeout(requestTimeout);
            }
            byte[] bytes = body.toByteArray();
            builder.method(method.name(), bytes.length == 0
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofByteArray(bytes));
            JdkHttpHeaders.apply(builder, headers);
            try {
                HttpResponse<byte[]> response = httpClient.send(builder.build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                return new JdkClientHttpResponse(response);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("HTTP request to " + uri + " was interrupted", e);
            }
        }
    }

    private static final class JdkClientHttpResponse implements ClientHttpResponse {
        private final int status;
        private final HttpHeaders headers;
        private final byte[] body;

        private JdkClientHttpResponse(HttpResponse<byte[]> response) {
            this.status = response.statusCode();
            this.headers = JdkHttpHeaders.toSpringHeaders(response);
            this.body = response.body();
        }

        @Override
        @NonNull
        public HttpStatusCode getStatusCode() {
            return HttpStatusCode.valueOf(status);
        }

        public int getRawStatusCode() {
            return status;
        }

        @Override
        @NonNull
        public String getStatusText() {
            // The JDK client does not expose a reason phrase; keep the status text empty so
            // error messages stay stable.
            return "";
        }

        @Override
        @NonNull
        public HttpHeaders getHeaders() {
            return headers;
        }

        @Override
        @NonNull
        public InputStream getBody() {
            return new ByteArrayInputStream(body);
        }

        @Override
        public void close() {
        }
    }
}
