package io.github.dimkich.integration.testing.web.client.config;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.message.TestMessages;
import io.github.dimkich.integration.testing.web.EnableTestWeb;
import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import io.github.dimkich.integration.testing.web.client.TestHttpClients;
import io.github.dimkich.integration.testing.web.config.WebConfiguration;
import io.github.dimkich.integration.testing.web.config.WebExclusions;
import io.github.dimkich.integration.testing.web.config.WebTestSettings;
import io.github.dimkich.integration.testing.web.connection.StreamingConnections;
import io.github.dimkich.integration.testing.web.connection.TestHttpClientWaitCompletion;
import io.github.dimkich.integration.testing.web.delivery.SseDelivery;
import io.github.dimkich.integration.testing.web.delivery.WsDelivery;
import io.github.dimkich.integration.testing.web.sse.SseConnect;
import io.github.dimkich.integration.testing.web.sse.SseConnectSetup;
import io.github.dimkich.integration.testing.web.sse.SseConnections;
import io.github.dimkich.integration.testing.web.ws.WebSocketConnect;
import io.github.dimkich.integration.testing.web.ws.WebSocketConnectSetup;
import io.github.dimkich.integration.testing.web.ws.WebSocketConnections;
import io.github.dimkich.integration.testing.web.ws.WebSocketTestClientSender;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;

/**
 * Configuration of the test HTTP clients. Imported by {@link EnableTestWeb}.
 * <p>
 * One client bean is registered per {@link EnableTestWeb.HttpClient} declaration. Without a
 * declaration a single disabled client is registered, so a test that injects the bean gets a
 * clear error when it tries to use it. SSE and WebSocket connections have separate registries and
 * share the delivery counters through the streaming connection coordinator.
 */
@Configuration
@Import({TestHttpClientWaitCompletion.class, SseConnectSetup.class, WebSocketConnectSetup.class,
        WebSocketTestClientSender.class, TestHttpClientFactory.class, WebExclusions.class})
public class TestHttpClientConfig {

    /**
     * Registers SSE and WebSocket connection declarations for XML test descriptions.
     *
     * @return test setup module
     */
    @Bean
    TestSetupModule httpClientTestSetupModule() {
        return new TestSetupModule().addSubTypes(SseConnect.class, WebSocketConnect.class);
    }

    /**
     * Registry of the clients declared by the test.
     * <p>
     * Client beans are registered programmatically, so the IDE cannot see them and reports
     * a false positive here.
     *
     * @param clients client beans by bean name
     * @return client registry
     */
    @Bean
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    TestHttpClients testHttpClients(Map<String, TestHttpClient> clients, WebTestSettings settings) {
        return TestHttpClients.of(clients, TestHttpClientNames.resolve(settings.httpClients()));
    }

    /**
     * Registry of SSE subscriptions to the system under test.
     */
    @Bean(destroyMethod = "close")
    SseConnections sseConnections(TestHttpClients clients, TestMessages testMessages,
                                  WebConfiguration configuration, SseDelivery delivery) {
        return new SseConnections(clients, testMessages, configuration.client().connectTimeout(), delivery);
    }

    /**
     * Registry of WebSocket connections to the system under test.
     */
    @Bean(destroyMethod = "close")
    WebSocketConnections webSocketConnections(TestHttpClients clients, TestMessages testMessages,
                                              WebConfiguration configuration, WsDelivery delivery) {
        return new WebSocketConnections(clients, testMessages, configuration.client().connectTimeout(),
                configuration.client().firstFrameTimeout(), delivery);
    }

    /**
     * Coordinator of SSE and WebSocket connections used by wait-completion.
     */
    @Bean(destroyMethod = "close")
    StreamingConnections streamingConnections(SseConnections sseConnections,
                                              WebSocketConnections webSocketConnections,
                                              SseDelivery sseDelivery, WsDelivery wsDelivery,
                                              WebConfiguration configuration) {
        return new StreamingConnections(sseConnections, webSocketConnections, sseDelivery, wsDelivery,
                configuration.client().deliveryTimeout(), configuration.client().awaitHandledFrames());
    }

    /**
     * Registers one {@link TestHttpClient} bean per declaration. Bean definitions are created
     * before regular beans, so {@link TestHttpClients} sees all clients.
     */
    @TestConfiguration
    public static class ClientConfig implements BeanFactoryPostProcessor {

        @Override
        public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
            WebTestSettings settings = beanFactory.getBean(WebTestSettings.class);
            String factoryBean = beanFactory.getBeanNamesForType(TestHttpClientFactory.class)[0];
            BeanDefinitionRegistry registry = (BeanDefinitionRegistry) beanFactory;
            List<String> names = TestHttpClientNames.resolve(settings.httpClients());
            if (names.isEmpty()) {
                BeanDefinition definition = BeanDefinitionBuilder.rootBeanDefinition(TestHttpClient.class)
                        .setFactoryMethodOnBean("createDisabledClient", factoryBean)
                        .getBeanDefinition();
                registry.registerBeanDefinition(TestHttpClientNames.DEFAULT_BEAN_NAME, definition);
                return;
            }
            for (String name : names) {
                BeanDefinition definition = BeanDefinitionBuilder.rootBeanDefinition(TestHttpClient.class)
                        .setFactoryMethodOnBean("createClient", factoryBean)
                        .addConstructorArgValue(name)
                        .getBeanDefinition();
                registry.registerBeanDefinition(name, definition);
            }
        }
    }
}
