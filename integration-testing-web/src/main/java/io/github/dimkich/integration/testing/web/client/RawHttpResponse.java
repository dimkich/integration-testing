package io.github.dimkich.integration.testing.web.client;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;

/**
 * Raw HTTP response returned by the transport before body conversion and error mapping.
 *
 * @param status     HTTP status
 * @param statusText status text, may be empty
 * @param headers    response headers
 * @param body       response body, may be {@code null}
 */
record RawHttpResponse(HttpStatusCode status, String statusText, HttpHeaders headers, byte[] body) {
}
