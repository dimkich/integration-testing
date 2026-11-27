package io.github.dimkich.integration.testing.web.client;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

import java.net.URI;

/**
 * Sends one prepared HTTP request and returns the raw response. Implementations differ only in
 * the transport: a real socket or {@code MockMvc}. Body encoding, cookies and error mapping are
 * handled by {@link TestHttpClient} and are shared by all transports.
 */
interface HttpTransport {

    /**
     * Sends the request.
     *
     * @param uri     absolute request URI
     * @param method  HTTP method
     * @param headers prepared request headers, including cookies and customizer headers
     * @param body    encoded request body, or {@code null} for an absent body
     * @return raw response
     */
    RawHttpResponse send(URI uri, HttpMethod method, HttpHeaders headers, byte[] body);
}
