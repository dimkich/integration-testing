package io.github.dimkich.integration.testing.web.embedded;

import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;

import java.net.URI;

/**
 * Client of the embedded test application bound to the {@code admin} test HTTP client. The
 * client uses a base URL with a path prefix, so the test covers several declared clients with
 * different base URLs and cookie stores.
 */
@RequiredArgsConstructor
public class MiniAdminClient {
    private final TestHttpClient client;

    /**
     * Logs in through the admin base URL and stores the session cookie in the admin client.
     *
     * @return response body
     */
    public String login() {
        ResponseEntity<String> response = client.exchange(
                RequestEntity.get(URI.create("login")).build(), String.class);
        return response.getBody();
    }
}
