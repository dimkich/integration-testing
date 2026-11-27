package io.github.dimkich.integration.testing.web.config;

import lombok.experimental.UtilityClass;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.web.client.RestTemplate;

/**
 * Registers {@code RestTemplate} bean definitions built by
 * {@link io.github.dimkich.integration.testing.web.client.TestRestTemplates}.
 */
@UtilityClass
public final class TestRestTemplateDefinition {

    /**
     * Registers a template bean.
     *
     * @param registry    bean definition registry
     * @param factoryBean bean name of the {@code TestRestTemplates} factory
     * @param beanName    template bean name
     * @param basePath    base URL used to resolve relative request URLs
     */
    public static void register(BeanDefinitionRegistry registry, String factoryBean, String beanName,
                                String basePath) {
        BeanDefinition definition = BeanDefinitionBuilder.rootBeanDefinition(RestTemplate.class)
                .setFactoryMethodOnBean("create", factoryBean)
                .addConstructorArgValue(basePath)
                .getBeanDefinition();
        registry.registerBeanDefinition(beanName, definition);
    }
}
