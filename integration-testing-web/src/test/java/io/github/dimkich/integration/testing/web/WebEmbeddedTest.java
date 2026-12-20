package io.github.dimkich.integration.testing.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.execution.StubBean;
import io.github.dimkich.integration.testing.execution.StubStaticMethods;
import io.github.dimkich.integration.testing.message.ExceptionMessageNormalizers;
import io.github.dimkich.integration.testing.wait.completion.MethodCountingAwait;
import io.github.dimkich.integration.testing.web.client.TestHttpClientCustomizer;
import io.github.dimkich.integration.testing.web.dto.ChargeResponse;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import io.github.dimkich.integration.testing.web.embedded.MiniConnectionProbe;
import io.github.dimkich.integration.testing.web.embedded.MiniWebSocketConfig;
import io.github.dimkich.integration.testing.web.miniapp.MiniApi;
import io.github.dimkich.integration.testing.web.miniapp.MiniApplication;
import io.github.dimkich.integration.testing.web.miniapp.MiniRestClient;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestTemplate;

import javax.net.ssl.SSLContext;
import java.net.URI;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

/**
 * Tests the test HTTP client against a real servlet application: ordinary HTTP calls, cookies,
 * SSE subscriptions and WebSocket connections.
 */
@MethodCountingAwait(pointcut = "t.name('io.github.dimkich.integration.testing.web.embedded.MiniWebSocketHandler')"
        + " && m.name('handleTextMessage')")
@StubBean(name = "testHttpClient", spy = true, methods = "resolve")
@StubBean(name = "jacksonObjectMapper", spy = true, methods = "writeValueAsString")
@StubStaticMethods(stubClass = SSLContext.class, spy = true, methods = "getInstance")
// basePath contains local.server.port: it must be resolved after the embedded server starts,
// not while bean definitions are post-processed.
@EnableTestWeb(
        httpClients = @EnableTestWeb.HttpClient(objectMapperRef = "jacksonObjectMapper"),
        restTemplates = @EnableTestWeb.RestTemplate(beanName = "embeddedRestTemplate",
                basePath = "http://localhost:${local.server.port}"),
        openApis = @EnableTestWeb.OpenApi(apiClass = MiniApi.class,
                basePath = "http://localhost:${local.server.port}"))
@SpringBootTest(classes = {MiniApplication.class, MiniWebSocketConfig.class,
        WebEmbeddedTest.EmbeddedConfig.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("test")
// The first-frame and delivery timeouts are shortened to keep the suite fast. The connect timeout
// is generous for ordinary connections, because the first TLS handshake on a loaded machine can
// take seconds; the timeout diagnostics override it per connection with one second. The mock server
// body limit is reduced so the limit tests do not send megabytes.
@TestPropertySource(properties = {
        "integration.testing.web.max-content-length=4KB",
        "integration.testing.web.client.first-frame-timeout=1s",
        "integration.testing.web.client.connect-timeout=30s",
        "integration.testing.web.client.delivery-timeout=1s"
})
public class WebEmbeddedTest {
    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @Autowired
    private MiniConnectionProbe miniConnectionProbe;

    @TestFactory
    Stream<DynamicNode> tests() {
        miniConnectionProbe.warmUpSecureWebSocket();
        return Stream.concat(dynamicTestBuilder.build("web-embedded.xml"),
                Stream.of(DynamicTest.dynamicTest("root exit closes connections", () -> {
                    if (!"none:[]:0".equals(miniConnectionProbe.connectionState())) {
                        throw new AssertionError("Connections were not closed on root exit: "
                                + miniConnectionProbe.connectionState());
                    }
                })));
    }

    /**
     * The {@code embeddedRestTemplate} bean is registered programmatically, so the IDE cannot
     * see it and reports a false positive on the qualifier.
     */
    @TestConfiguration
    @Import(WebProbeConfig.class)
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    static class EmbeddedConfig {
        /**
         * Provides the Jackson 2 mapper under a stable name. Boot 3 creates it automatically, while
         * Boot 4 can build a {@code JsonMapper} subclass or omit the mapper entirely, which breaks
         * both stubbing by name and exact class matching.
         */
        @Bean
        @Primary
        ObjectMapper jacksonObjectMapper() {
            return new ObjectMapper();
        }

        @Bean
        TestSetupModule embeddedTestSetupModule() {
            return new TestSetupModule().addSubTypes(ChatMessage.class, ChargeResponse.class, URI.class,
                            InterruptedException.class, TimeoutException.class, NoSuchAlgorithmException.class)
                    .addExceptionMessageNormalizer(ExceptionMessageNormalizers.jackson())
                    .addExceptionMessageNormalizer(ExceptionMessageNormalizers.springHttp());
        }

        @Bean
        MiniRestClient embeddedRestClient(@Qualifier("embeddedRestTemplate") RestTemplate restTemplate) {
            return new MiniRestClient(restTemplate);
        }

        @Bean
        TestHttpClientCustomizer tokenCustomizer() {
            return (client, method, uri, headers) ->
                    headers.set(HttpHeaders.AUTHORIZATION, "Bearer token-" + client.getName());
        }

        @Bean
        @SuppressWarnings("UastIncorrectHttpHeaderInspection")
        TestHttpClientCustomizer factoryCustomizer() {
            return TestHttpClientCustomizer.headers(headers -> headers.set("X-Factory", "yes"));
        }

        @Bean
        @SuppressWarnings("UastIncorrectHttpHeaderInspection")
        static BeanFactoryPostProcessor restTemplateHeaderCustomizer() {
            return beanFactory -> BootTestRestTemplateCustomizer.register(beanFactory,
                    restTemplate -> restTemplate.getInterceptors().add(
                            (request, body, execution) -> {
                                request.getHeaders().set("X-Rest-Template", "yes");
                                return execution.execute(request, body);
                            }));
        }
    }
}
