package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.web.EnableTestWeb;
import io.github.dimkich.integration.testing.web.client.TestRestTemplates;
import io.github.dimkich.integration.testing.web.config.WebTestSettings;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Registers {@code RestTemplate} beans bound to the test web environment. Plain templates are
 * declared by {@code @EnableTestWeb.RestTemplate}; OpenAPI clients use the same
 * {@link TestRestTemplates} provider.
 */
@Configuration
@ConditionalOnClass(RestTemplate.class)
@Import(TestRestTemplates.class)
public class WebTestRestTemplateConfig {

    /**
     * Registers one {@code RestTemplate} bean per declaration. Bean definitions are created
     * before regular beans, so the test class can inject the templates directly.
     */
    @TestConfiguration
    public static class TestRestTemplateRegistrar implements BeanFactoryPostProcessor {

        @Override
        public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
            List<EnableTestWeb.RestTemplate> restTemplates = beanFactory.getBean(WebTestSettings.class)
                    .restTemplates();
            if (restTemplates.isEmpty()) {
                return;
            }
            String factoryBean = beanFactory.getBeanNamesForType(TestRestTemplates.class)[0];
            Set<String> names = new HashSet<>();
            for (EnableTestWeb.RestTemplate testRestTemplate : restTemplates) {
                if (!names.add(testRestTemplate.beanName())) {
                    throw new IllegalStateException("Duplicate @EnableTestWeb.RestTemplate beanName ["
                            + testRestTemplate.beanName() + "]");
                }
                TestRestTemplateDefinition.register((BeanDefinitionRegistry) beanFactory, factoryBean,
                        testRestTemplate.beanName(), testRestTemplate.basePath());
            }
        }
    }
}
