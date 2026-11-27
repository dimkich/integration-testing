package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.message.AbstractMessage;
import io.github.dimkich.integration.testing.web.dispatch.HttpResponseFactory;
import io.github.dimkich.integration.testing.web.dispatch.HttpResponseSender;
import io.github.dimkich.integration.testing.web.dispatch.MultiValueMatcher;
import io.github.dimkich.integration.testing.web.dispatch.StubBodyMatcher;
import io.github.dimkich.integration.testing.web.dispatch.WebRequestRouterFactory;
import io.github.dimkich.integration.testing.web.dispatch.WebStubMatcher;
import io.github.dimkich.integration.testing.web.dispatch.WebStubRegistry;
import io.github.dimkich.integration.testing.web.serde.FormUrlEncodedDeserializerFactory;
import io.github.dimkich.integration.testing.web.serde.FormUrlEncodedSerializerFactory;
import io.github.dimkich.integration.testing.web.serde.WebSerdeResolver;
import io.github.dimkich.integration.testing.web.server.WebDispatcherFactory;
import io.github.dimkich.integration.testing.web.server.WebServerBootstrap;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import io.github.dimkich.integration.testing.web.server.WebServerPropertySource;
import io.github.dimkich.integration.testing.web.sse.Sse;
import io.github.dimkich.integration.testing.web.sse.SseMessageSender;
import io.github.dimkich.integration.testing.web.sse.SseWriter;
import io.github.dimkich.integration.testing.web.stream.ChannelSessionRegistry;
import io.github.dimkich.integration.testing.web.ws.WebSocketMessage;
import io.github.dimkich.integration.testing.web.ws.WebSocketMessageSender;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.core.PriorityOrdered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Configuration of the embedded web server subsystem. Imported by
 * {@link io.github.dimkich.integration.testing.web.EnableTestWeb}.
 */
@Configuration
@EnableConfigurationProperties(WebProperties.class)
@Import({WebServerConfig.PostProcessor.class, ExcludedFieldsResolver.class,
        WebStubRegistry.class, WebStubMatcher.class, StubBodyMatcher.class, MultiValueMatcher.class,
        WebSerdeResolver.class, WebRequestRouterFactory.class,
        HttpResponseFactory.class, HttpResponseSender.class, SseWriter.class,
        ChannelSessionRegistry.class,
        WebSocketMessageSender.class, SseMessageSender.class,
        FormUrlEncodedSerializerFactory.class, FormUrlEncodedDeserializerFactory.class})
public class WebServerConfig {

    /**
     * Validates the bound configuration and exposes its normalized snapshot to the subsystem.
     *
     * @param properties bound web configuration
     * @param merger     property inheritance merger of the test context
     * @return normalized configuration
     */
    @Bean
    WebConfiguration webConfiguration(WebProperties properties, PropertyInheritanceMerger merger) {
        return new WebConfigurationNormalizer(properties, merger).normalize();
    }

    /**
     * Registers streaming message records for XML/JSON test descriptions.
     *
     * @return test setup module
     */
    @Bean
    TestSetupModule webServerTestSetupModule() {
        return new TestSetupModule()
                .addParentType(AbstractMessage.class)
                .addSubTypes(Sse.class, WebSocketMessage.class);
    }

    /**
     * Starts every configured server before ordinary singleton beans are created and publishes
     * their actual ports and URLs into the environment.
     */
    public static class PostProcessor implements BeanDefinitionRegistryPostProcessor, EnvironmentAware,
            PriorityOrdered {
        private Environment environment;
        private WebServerManager manager;

        @Override
        public int getOrder() {
            return Ordered.HIGHEST_PRECEDENCE;
        }

        @Override
        public void postProcessBeanDefinitionRegistry(@NonNull BeanDefinitionRegistry registry) throws BeansException {
            if (registry.containsBeanDefinition("webServerManager")) {
                throw new IllegalStateException("Bean 'webServerManager' is reserved by @EnableTestWeb; "
                        + "the embedded servers start before ordinary beans and cannot be replaced");
            }
            BeanFactory beanFactory = (BeanFactory) registry;
            Supplier<WebDispatcherFactory> dispatch = () -> beanFactory.getBean(WebDispatcherFactory.class);
            Supplier<WebConfiguration> configuration = () -> beanFactory
                    .getBeanProvider(WebConfiguration.class).getIfAvailable();
            manager = new WebServerBootstrap(environment, dispatch, configuration).start();
            AbstractBeanDefinition definition = BeanDefinitionBuilder
                    .genericBeanDefinition(WebServerManager.class, () -> manager)
                    .getBeanDefinition();
            definition.setDestroyMethodName("stop");
            registry.registerBeanDefinition("webServerManager", definition);
        }

        @Override
        public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) throws BeansException {
            Map<String, Object> properties = manager.getEnvironmentProperties();
            if (!properties.isEmpty() && environment instanceof ConfigurableEnvironment configurableEnvironment) {
                configurableEnvironment.getPropertySources().addFirst(new WebServerPropertySource(properties));
            }
        }

        @Override
        public void setEnvironment(@NonNull Environment environment) {
            this.environment = environment;
        }
    }
}
