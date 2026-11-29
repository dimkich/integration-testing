package io.github.dimkich.integration.testing.web;

import io.github.dimkich.integration.testing.web.boot.BootClassResolver;
import io.github.dimkich.integration.testing.web.client.TestRestTemplateCustomizer;
import lombok.experimental.UtilityClass;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Registers a {@code RestTemplateCustomizer} bean of the active Spring Boot line. The interface
 * lives in different packages on Spring Boot 3 and 4, so a proxy for the present version is
 * registered directly in the bean factory.
 */
@UtilityClass
final class BootTestRestTemplateCustomizer {
    private static final String BOOT3_TYPE = "org.springframework.boot.web.client.RestTemplateCustomizer";
    private static final String BOOT4_TYPE = "org.springframework.boot.restclient.RestTemplateCustomizer";
    private static final String BEAN_NAME = "restTemplateHeaderCustomizerBean";

    /**
     * Registers a customizer bean.
     *
     * @param beanFactory bean factory to register the bean in
     * @param customizer  customization to apply
     */
    static void register(ConfigurableListableBeanFactory beanFactory,
                         TestRestTemplateCustomizer customizer) {
        Class<?> type = BootClassResolver.resolve(beanFactory.getBeanClassLoader(), BOOT3_TYPE, BOOT4_TYPE);
        if (type == null) {
            throw new IllegalStateException("No RestTemplateCustomizer type found");
        }
        Object proxy = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                new CustomizerInvocationHandler(customizer));
        beanFactory.registerSingleton(BEAN_NAME, proxy);
    }

    private static final class CustomizerInvocationHandler implements InvocationHandler {
        private final TestRestTemplateCustomizer customizer;

        private CustomizerInvocationHandler(TestRestTemplateCustomizer customizer) {
            this.customizer = customizer;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "RestTemplateCustomizer(test)";
                    default -> null;
                };
            }
            if ("customize".equals(method.getName()) && args != null && args.length == 1
                    && args[0] instanceof RestTemplate restTemplate) {
                customizer.customize(restTemplate);
                return null;
            }
            throw new UnsupportedOperationException(method.toString());
        }
    }
}
