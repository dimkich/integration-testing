package io.github.dimkich.integration.testing.web;

import io.github.dimkich.integration.testing.web.connection.StreamingConnections;
import io.github.dimkich.integration.testing.web.client.TestHttpClients;
import io.github.dimkich.integration.testing.web.sse.SseConnect;
import io.github.dimkich.integration.testing.web.miniapp.MiniApplication;
import io.github.dimkich.integration.testing.web.miniapp.MiniHttpClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.RequestEntity;
import org.springframework.test.annotation.DirtiesContext;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests a test class that declares no HTTP client: the default client bean exists but is
 * disabled, so using it fails with a clear message.
 */
@EnableTestWeb
@SpringBootTest(classes = MiniApplication.class, webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class WebDisabledClientTest {
    private static final String NOT_ENABLED = "Test HTTP client is not enabled; declare "
            + "@EnableTestWeb(httpClients = @EnableTestWeb.HttpClient)";

    @Autowired
    private MiniHttpClient miniHttpClient;

    @Autowired
    private TestHttpClients clients;

    @Autowired
    private StreamingConnections connections;

    @Test
    void disabledClientWithoutDeclaration() {
        assertThatThrownBy(miniHttpClient::login)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Test HTTP client is not enabled; declare "
                        + "@EnableTestWeb(httpClients = @EnableTestWeb.HttpClient(...))");
    }

    @Test
    void noDeclaredClients() {
        assertThat(clients.isEmpty()).isTrue();
        assertThat(clients.isEmbedded()).isFalse();
    }

    @Test
    void noDeclaredClientNames() {
        assertThatThrownBy(() -> clients.resolve(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(NOT_ENABLED);
    }

    @Test
    void disabledConnections() {
        SseConnect init = new SseConnect();
        init.setConnection("probe");
        init.setRequest(new RequestEntity<>(HttpMethod.GET, URI.create("/sut/sse")));
        assertThatThrownBy(() -> connections.sse(init, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(NOT_ENABLED);
    }
}
