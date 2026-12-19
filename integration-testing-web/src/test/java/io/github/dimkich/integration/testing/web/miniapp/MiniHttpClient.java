package io.github.dimkich.integration.testing.web.miniapp;

import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.dto.ChargeResponse;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Exercises the test HTTP client over ordinary requests, forms and multipart bodies.
 * <p>
 * The {@code testHttpClient} bean is registered programmatically, so the IDE cannot see it and
 * reports a false positive on the qualifier.
 */
@Component
@RequiredArgsConstructor
@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
public class MiniHttpClient {
    @Qualifier("testHttpClient")
    private final TestHttpClient client;

    /**
     * Sends a request described by a {@link RequestEntity}.
     *
     * @param request request to send
     * @return response
     */
    public ResponseEntity<String> exchange(RequestEntity<String> request) {
        return client.exchange(request, String.class);
    }

    /**
     * Sends a GET request.
     *
     * @param path request path
     * @return response
     */
    public ResponseEntity<String> get(String path) {
        return client.exchange(RequestEntity.get(URI.create(path)).build(), String.class);
    }

    /**
     * Sends a GET request with a URI variable.
     *
     * @param id path variable
     * @return response
     */
    public String plainWithVariables(String id) {
        return client.exchange("/mini/plain/{id}", HttpMethod.GET, null, String.class, id).getBody();
    }

    /**
     * Reads a JSON array through a parameterized response type.
     *
     * @return joined values
     */
    public String list() {
        List<String> body = client.exchange(RequestEntity.get(URI.create("/mini/list")).build(),
                new ParameterizedTypeReference<List<String>>() {
                }).getBody();
        return body == null ? "" : String.join(",", body);
    }

    /**
     * Sends a request described by separate parts and a non-empty entity.
     *
     * @return response body
     */
    public String entityOverload() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.ACCEPT_LANGUAGE, "en");
        return client.exchange("/mini/echo", HttpMethod.POST,
                new HttpEntity<>("payload", headers), String.class).getBody();
    }

    /**
     * Sends a GET request to an absolute URL built from the base URI of the client.
     *
     * @return response body
     */
    public String absolute() {
        URI base = client.getBaseUri();
        return client.exchange(RequestEntity.get(base.resolve("/mini/plain/1")).build(), String.class)
                .getBody();
    }

    /**
     * Sends a binary body without an explicit content type.
     *
     * @return response body
     */
    public String bytes() {
        return client.exchange(new RequestEntity<>(new byte[]{1, 2, 3}, HttpMethod.POST,
                URI.create("/mini/bytes")), String.class).getBody();
    }

    /**
     * Sends a request that has no response body.
     *
     * @return response status
     */
    public String noContent() {
        return String.valueOf(client.exchange(RequestEntity.get(URI.create("/mini/no-content")).build(),
                Void.class).getStatusCode().value());
    }

    /**
     * Reads a response whose content type no configured converter supports.
     *
     * @return error message or {@code read} when the response was converted
     */
    public String csvAsDto() {
        try {
            client.exchange(RequestEntity.get(URI.create("/mini/csv")).build(), ChargeResponse.class);
            return "read";
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
    }

    /**
     * Sends a request and returns the response status, including error statuses.
     *
     * @param path request path
     * @return response status
     */
    public String status(String path) {
        try {
            return String.valueOf(get(path).getStatusCode().value());
        } catch (HttpClientErrorException | HttpServerErrorException e) {
            return String.valueOf(e.getStatusCode().value());
        }
    }

    /**
     * Calls an endpoint that fails and carries a response header excluded by the test
     * configuration. The exception is asserted by XML tests.
     */
    public void excludedError() {
        client.exchange(RequestEntity.get(URI.create("/mini/excluded-error")).build(), String.class);
    }

    /**
     * Calls an endpoint that fails with a server error. The exception is asserted by XML tests.
     */
    public void serverError() {
        client.exchange(RequestEntity.get(URI.create("/mini/fail")).build(), String.class);
    }

    /**
     * Returns the session cookie or {@code none}.
     *
     * @return cookie value
     */
    public String whoami() {
        return client.exchange(RequestEntity.get(URI.create("/mini/whoami")).build(), String.class)
                .getBody();
    }

    /**
     * Clears cookies stored by the client.
     */
    public void clearCookies() {
        client.clearCookies();
    }

    /**
     * Sends a request with a header managed by the transport. The header must be ignored.
     *
     * @return response body
     */
    public String restrictedHeader() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.HOST, "ignored.example");
        return client.exchange(new RequestEntity<>(headers, HttpMethod.GET, URI.create("/mini/whoami")),
                String.class).getBody();
    }

    /**
     * Returns the test token header set by the customizer.
     *
     * @return token or {@code none}
     */
    public String header() {
        return client.exchange(RequestEntity.get(URI.create("/mini/header")).build(), String.class)
                .getBody();
    }

    /**
     * Returns the header set by the short customizer factory.
     *
     * @return header value or {@code none}
     */
    public String headerFactory() {
        return client.exchange(RequestEntity.get(URI.create("/mini/header-factory")).build(), String.class)
                .getBody();
    }

    /**
     * Sends a body that no converter can write.
     *
     * @return error message
     */
    public String unsupportedBody() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_PLAIN);
        try {
            client.exchange(new RequestEntity<>(new ChatMessage("x"), headers, HttpMethod.POST,
                    URI.create("/mini/echo")), String.class);
            return "sent";
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
    }

    /**
     * Uploads a multipart file.
     *
     * @param content file content
     * @return file name and size returned by the controller
     */
    public ResponseEntity<String> upload(String content) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "file.txt";
            }
        });
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return client.exchange(new RequestEntity<>(body, headers, HttpMethod.POST,
                URI.create("/mini/upload")), String.class);
    }

    /**
     * Sends a form body without an explicit content type.
     *
     * @param value form value
     * @return response of the controller
     */
    public String formWithoutContentType(String value) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("value", value);
        return client.exchange(RequestEntity.post(URI.create("/mini/form")).body(body), String.class)
                .getBody();
    }

    /**
     * Sends a form-urlencoded request.
     *
     * @param value form value
     * @return response of the controller
     */
    public ResponseEntity<String> form(String value) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("value", value);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        return client.exchange(new RequestEntity<>(body, headers, HttpMethod.POST,
                URI.create("/mini/form")), String.class);
    }

    /**
     * Calls an endpoint whose response contains a header and a body field excluded by the test
     * configuration.
     *
     * @return response after field exclusion
     */
    public ResponseEntity<Map<String, String>> excluded() {
        return client.exchange(RequestEntity.get(URI.create("/mini/excluded")).build(),
                new ParameterizedTypeReference<>() {
                });
    }

    /**
     * Logs in and stores the session cookie in the client. The response is asserted by XML tests,
     * so the return value has no Java caller.
     *
     * @return response body
     */
    @SuppressWarnings("UnusedReturnValue")
    public String login() {
        ResponseEntity<String> response = client.exchange(
                RequestEntity.get(URI.create("/sut/login")).build(), String.class);
        return response.getBody();
    }

    /**
     * Logs out by deleting the session cookie stored in the client.
     *
     * @return response body
     */
    public String logout() {
        ResponseEntity<String> response = client.exchange(
                RequestEntity.get(URI.create("/sut/logout")).build(), String.class);
        return response.getBody();
    }

    /**
     * Logs in with an invalid {@code Set-Cookie} response header. The client must ignore the
     * cookie.
     *
     * @return response body
     */
    public String invalidCookieLogin() {
        ResponseEntity<String> response = client.exchange(
                RequestEntity.get(URI.create("/sut/login-invalid")).build(), String.class);
        return response.getBody();
    }

    /**
     * Pushes an SSE event through the controller of the embedded test application.
     *
     * @param text message text
     * @return response body
     */
    public String push(String text) {
        ResponseEntity<String> response = client.exchange(
                RequestEntity.post(URI.create("/sut/sse/push")).body(new ChatMessage(text)), String.class);
        return response.getBody();
    }
}
