package io.github.dimkich.integration.testing.web.server;

import io.github.dimkich.integration.testing.web.config.WebEndpointIndex;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.net.BindException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebServerBootstrapTest {
    @Test
    void startsNothingWithoutConfiguration() {
        WebServerManager manager = new WebServerBootstrap(new MockEnvironment(), () -> null, () -> null).start();
        try {
            assertThat(manager.getServers()).isEmpty();
        } finally {
            manager.stop();
        }
    }

    @Test
    void startsConfiguredServer() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("integration.testing.web.servers.default.port", "0");
        WebServerManager manager = new WebServerBootstrap(environment, () -> null, () -> null).start();
        try {
            assertThat(manager.getServers()).containsOnlyKeys("default");
            assertThat(manager.getUrl("default")).startsWith("http://localhost:");
            String url = manager.getUrl("default");
            manager.start();
            assertThat(manager.getUrl("default")).isEqualTo(url);
            assertThat(manager.getServer("default").getEndpoints().hasHttp("/api/charge", "POST")).isFalse();
            assertThat(WebEndpointIndex.empty().hasHttp("/api/charge", "POST")).isFalse();
        } finally {
            manager.stop();
        }
    }

    @Test
    void failsWhenPortIsAlreadyInUse() {
        WebServerManager first = new WebServerBootstrap(new MockEnvironment()
                .withProperty("integration.testing.web.servers.first.port", "0"), () -> null, () -> null).start();
        try {
            String port = String.valueOf(first.getServer("first").getActualPort());
            MockEnvironment busy = new MockEnvironment()
                    .withProperty("integration.testing.web.servers.second.port", port);
            assertThatThrownBy(() -> new WebServerBootstrap(busy, () -> null, () -> null).start())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Failed to start embedded web servers")
                    .hasRootCauseInstanceOf(BindException.class);
        } finally {
            first.stop();
        }
    }
}
