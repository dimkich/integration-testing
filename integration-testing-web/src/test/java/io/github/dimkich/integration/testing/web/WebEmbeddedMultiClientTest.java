package io.github.dimkich.integration.testing.web;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.message.ExceptionMessageNormalizers;
import io.github.dimkich.integration.testing.wait.completion.MethodCountingAwait;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import io.github.dimkich.integration.testing.web.embedded.MiniAdminClient;
import io.github.dimkich.integration.testing.web.embedded.MiniWebSocketConfig;
import io.github.dimkich.integration.testing.web.miniapp.MiniApplication;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import java.util.stream.Stream;

/**
 * Tests several test HTTP clients declared by one test: every client has its own base URL and
 * cookie store, and SSE/WebSocket connections select their client by name.
 */
@MethodCountingAwait(pointcut = "t.name('io.github.dimkich.integration.testing.web.embedded.MiniWebSocketHandler')"
        + " && m.name('handleTextMessage')")
@EnableTestWeb(httpClients = {
        @EnableTestWeb.HttpClient,
        @EnableTestWeb.HttpClient(beanName = "admin",
                baseUrl = "http://localhost:${local.server.port}/sut/")
})
@SpringBootTest(classes = {MiniApplication.class, MiniWebSocketConfig.class,
        WebEmbeddedMultiClientTest.EmbeddedMultiConfig.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "integration.testing.web.client.first-frame-timeout=2s")
public class WebEmbeddedMultiClientTest {
    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("web-embedded-multi.xml");
    }

    /**
     * The {@code admin} client is registered programmatically, so the IDE cannot see it and
     * reports a false positive on the qualifier.
     */
    @TestConfiguration
    @Import(WebProbeConfig.class)
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    static class EmbeddedMultiConfig {
        @Bean
        TestSetupModule embeddedMultiTestSetupModule() {
            return new TestSetupModule().addSubTypes(ChatMessage.class)
                    .addExceptionMessageNormalizer(ExceptionMessageNormalizers.jackson())
                    .addExceptionMessageNormalizer(ExceptionMessageNormalizers.springHttp());
        }

        @Bean
        MiniAdminClient miniAdminClient(@Qualifier("admin") TestHttpClient client) {
            return new MiniAdminClient(client);
        }
    }
}
