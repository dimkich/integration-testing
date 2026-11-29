package io.github.dimkich.integration.testing.web.boot;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;
import org.springframework.test.web.servlet.setup.MockMvcConfigurer;
import org.springframework.web.context.WebApplicationContext;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Registers a {@code MockMvcBuilderCustomizer} that sets the local port of a MockMvc request to
 * its server port.
 * <p>
 * The interface lives in {@code org.springframework.boot.test.autoconfigure.web.servlet} on
 * Spring Boot 3 and in {@code org.springframework.boot.webmvc.test.autoconfigure} on Spring Boot 4.
 * Both versions have the same {@code customize(ConfigurableMockMvcBuilder)} method, so the bean
 * is registered as a proxy for whichever interface is present.
 */
@Configuration
public class BootMockMvcCustomizer {
    private static final String BOOT3_TYPE =
            "org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer";
    private static final String BOOT4_TYPE =
            "org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer";
    private static final String BEAN_NAME =
            "io.github.dimkich.integration.testing.web.mockMvcPortCustomizer";

    private static final MockMvcConfigurer LOCAL_PORT = new MockMvcConfigurer() {
        @Override
        @SuppressWarnings("NullableProblems")
        public RequestPostProcessor beforeMockMvcCreated(ConfigurableMockMvcBuilder<?> builder,
                                                         WebApplicationContext context) {
            return request -> {
                request.setLocalPort(request.getServerPort());
                return request;
            };
        }
    };

    /**
     * Registers the customizer for Spring Boot 3.
     *
     * @return bean factory post-processor
     */
    @Bean
    @ConditionalOnClass(name = BOOT3_TYPE)
    static BeanFactoryPostProcessor boot3MockMvcPortCustomizer() {
        return beanFactory -> registerPortCustomizer(beanFactory, BOOT3_TYPE);
    }

    /**
     * Registers the customizer for Spring Boot 4.
     *
     * @return bean factory post-processor
     */
    @Bean
    @ConditionalOnClass(name = BOOT4_TYPE)
    static BeanFactoryPostProcessor boot4MockMvcPortCustomizer() {
        return beanFactory -> registerPortCustomizer(beanFactory, BOOT4_TYPE);
    }

    private static void registerPortCustomizer(ConfigurableListableBeanFactory beanFactory, String typeName) {
        Class<?> type = BootClassResolver.resolve(beanFactory.getBeanClassLoader(), typeName);
        if (type == null) {
            return;
        }
        Object customizer = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                new PortCustomizerInvocationHandler());
        beanFactory.registerSingleton(BEAN_NAME, customizer);
    }

    private static final class PortCustomizerInvocationHandler implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "MockMvcBuilderCustomizer(local port)";
                    default -> null;
                };
            }
            if ("customize".equals(method.getName()) && args != null && args.length == 1
                    && args[0] instanceof ConfigurableMockMvcBuilder<?> builder) {
                builder.apply(LOCAL_PORT);
                return null;
            }
            throw new UnsupportedOperationException(method.toString());
        }
    }
}
