package io.github.dimkich.integration.testing.web.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import io.github.dimkich.integration.testing.web.config.FieldExclusions;
import lombok.AccessLevel;
import lombok.Getter;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.InputStream;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Test client for the system under test. It supports ordinary HTTP calls, SSE subscriptions and
 * WebSocket connections through one API.
 * <p>
 * The test may declare several clients; every bean is an independent client with its own base URL
 * and cookie store. The bean name is returned by {@link #getName()}.
 * <p>
 * The HTTP part mirrors {@code RestTemplate.exchange}, so tests can describe requests with
 * {@link RequestEntity} and receive {@link ResponseEntity} values. In the {@code MOCK} web
 * environment requests are dispatched through {@code MockMvc}; in an embedded servlet
 * environment they are sent by a real {@code HttpClient}. SSE and WebSocket transports need a
 * real server and are unavailable in the {@code MOCK} environment.
 * <p>
 * Multipart and form bodies are serialized by Spring {@code HttpMessageConverter}s, so no manual
 * boundary handling is needed.
 */
public class TestHttpClient {
    @Getter
    private final String name;
    @Getter(AccessLevel.PACKAGE)
    private final boolean enabled;
    @Getter(AccessLevel.PACKAGE)
    private final boolean embedded;
    @Getter
    private final ObjectMapper objectMapper;

    private final String baseUrl;
    private final Environment environment;
    private final List<TestHttpClientCustomizer> customizers;
    private final FieldExclusionTree excludedHeaders;
    private final FieldExclusionTree excludedBody;
    private final TestCookieStore cookieStore = new TestCookieStore();
    private final HttpMessageCodec codec;
    private final HttpTransport transport;
    private final StreamingTransport streaming;

    private volatile URI baseUri;

    /**
     * Creates the client.
     *
     * @param settings client settings
     */
    public TestHttpClient(TestHttpClientSettings settings) {
        this.name = settings.name();
        this.enabled = settings.enabled();
        this.embedded = settings.embedded();
        this.baseUrl = settings.baseUrl();
        this.environment = settings.environment();
        this.objectMapper = settings.objectMapper();
        this.customizers = settings.customizers();
        this.excludedHeaders = settings.excludedHeaders();
        this.excludedBody = settings.excludedBody();
        this.codec = new HttpMessageCodec(settings.objectMapper());
        this.transport = settings.transports().http();
        this.streaming = settings.transports().streaming();
    }

    /**
     * Sends a request and converts the response body to the given type.
     *
     * @param request      request to send
     * @param responseType expected response body type
     * @param <T>          response body type
     * @return response with status, headers and converted body
     */
    public <T> ResponseEntity<T> exchange(RequestEntity<?> request, Class<T> responseType) {
        return exchange(request, responseType, responseType);
    }

    /**
     * Sends a request and converts the response body to the given generic type.
     *
     * @param request      request to send
     * @param responseType expected response body type
     * @param <T>          response body type
     * @return response with status, headers and converted body
     */
    public <T> ResponseEntity<T> exchange(RequestEntity<?> request, ParameterizedTypeReference<T> responseType) {
        return exchange(request, responseType.getType(), null);
    }

    /**
     * Sends a request described by separate parts, like {@code RestTemplate.exchange}.
     *
     * @param url           request URL, may contain URI variables
     * @param method        HTTP method
     * @param requestEntity request headers and body, may be {@code null}
     * @param responseType  expected response body type
     * @param uriVariables  URI variables
     * @param <T>           response body type
     * @return response with status, headers and converted body
     */
    public <T> ResponseEntity<T> exchange(String url, HttpMethod method, HttpEntity<?> requestEntity,
                                          Class<T> responseType, Object... uriVariables) {
        URI uri = UriComponentsBuilder.fromUriString(url).buildAndExpand(uriVariables).toUri();
        RequestEntity.BodyBuilder builder = RequestEntity.method(method, uri);
        if (requestEntity != null) {
            builder.headers(requestEntity.getHeaders());
        }
        RequestEntity<?> built = requestEntity == null || requestEntity.getBody() == null
                ? builder.build()
                : builder.body(requestEntity.getBody());
        return exchange(built, responseType);
    }

    private <T> ResponseEntity<T> exchange(RequestEntity<?> request, Type bodyType, Class<T> bodyClass) {
        requireEnabled();
        URI uri = resolve(request.getUrl());
        HttpHeaders headers = prepareHeaders(request.getHeaders(), request.getMethod(), uri);
        byte[] payload = codec.encode(request.getBody(), headers);
        RawHttpResponse response = transport.send(uri, request.getMethod(), headers, payload);
        cookieStore.store(response.headers());
        HttpHeaders prepared = new HttpHeaders();
        Map<String, List<String>> headerValues = BootHttpHeaders.toMap(response.headers());
        excludedHeaders.process(headerValues);
        BootHttpHeaders.replace(prepared, headerValues);
        checkError(response.status().value(), response.statusText(), prepared, response.body());
        T result = codec.decode(response.body(), response.headers(), response.status(), bodyType, bodyClass);
        FieldExclusions.processBody(excludedBody, result);
        return new ResponseEntity<>(result, BootHttpHeaders.asMultiValueMap(prepared), response.status());
    }

    /**
     * Resolves a request URL against the base URL of the client.
     *
     * @param url absolute or relative request URL
     * @return absolute request URL
     */
    public URI resolve(URI url) {
        if (url.isAbsolute()) {
            return url;
        }
        URI base = currentBaseUri();
        if (base == null) {
            throw new IllegalStateException("Base URL of the test HTTP client is not configured");
        }
        return base.resolve(url);
    }

    /**
     * Returns the base URL of the application under test.
     *
     * @return base URL, or {@code null} when it cannot be resolved yet
     */
    public URI getBaseUri() {
        return currentBaseUri();
    }

    private URI currentBaseUri() {
        URI cached = baseUri;
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            if (baseUri != null) {
                return baseUri;
            }
            baseUri = WebBaseUris.resolve(baseUrl, embedded, environment);
            return baseUri;
        }
    }

    /**
     * Opens an SSE subscription. The URI and headers must already be resolved and prepared by
     * {@link #resolve(URI)} and {@link #prepareHeaders(HttpHeaders, HttpMethod, URI)}.
     *
     * @param uri     absolute request URI
     * @param headers prepared request headers
     * @return response whose body is the event stream
     */
    public CompletableFuture<HttpResponse<InputStream>> openSse(URI uri, HttpHeaders headers) {
        return streaming.openSse(uri, headers);
    }

    /**
     * Opens a WebSocket connection. The URI and headers must already be resolved and prepared by
     * {@link #resolve(URI)} and {@link #prepareHeaders(HttpHeaders, HttpMethod, URI)}.
     *
     * @param uri       absolute WebSocket URI
     * @param headers   prepared handshake headers
     * @param protocols requested subprotocols, may be empty
     * @param listener  frame listener of the connection
     * @return completed when the handshake is done
     */
    public CompletableFuture<WebSocket> openWebSocket(URI uri, HttpHeaders headers, List<String> protocols,
                                                      WebSocket.Listener listener) {
        return streaming.openWebSocket(uri, headers, protocols, listener);
    }

    /**
     * Copies request headers, applies customizers and adds stored cookies.
     *
     * @param source source headers
     * @param method HTTP method of the request
     * @param uri    resolved absolute request URI
     * @return mutable prepared headers
     */
    public HttpHeaders prepareHeaders(HttpHeaders source, HttpMethod method, URI uri) {
        HttpHeaders headers = new HttpHeaders();
        BootHttpHeaders.copy(source, headers);
        for (TestHttpClientCustomizer customizer : customizers) {
            customizer.customize(this, method, uri, headers);
        }
        cookieStore.apply(headers);
        return headers;
    }

    /**
     * Clears cookies stored by the client.
     */
    public void clearCookies() {
        cookieStore.clear();
    }

    private void checkError(int status, String statusText, HttpHeaders headers, byte[] body) {
        if (status < 400) {
            return;
        }
        HttpStatusCode statusCode = HttpStatusCode.valueOf(status);
        String text = statusText == null ? "" : statusText;
        if (status < 500) {
            throw HttpClientErrorException.create(statusCode, text, headers, body, StandardCharsets.UTF_8);
        }
        throw HttpServerErrorException.create(statusCode, text, headers, body, StandardCharsets.UTF_8);
    }

    private void requireEnabled() {
        if (!enabled) {
            throw new IllegalStateException(
                    "Test HTTP client is not enabled; declare @EnableTestWeb(httpClients = @EnableTestWeb.HttpClient(...))");
        }
    }
}
