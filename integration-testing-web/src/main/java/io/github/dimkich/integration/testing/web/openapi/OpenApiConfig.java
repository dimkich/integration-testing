package io.github.dimkich.integration.testing.web.openapi;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.web.EnableTestWeb;
import io.github.dimkich.integration.testing.web.client.MockMvcClientHttpRequestMultipartFactory;
import io.github.dimkich.integration.testing.web.client.TestRestTemplates;
import io.github.dimkich.integration.testing.web.config.TestRestTemplateDefinition;
import io.github.dimkich.integration.testing.web.config.WebTestSettings;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.RuntimeBeanReference;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;

/**
 * Registers OpenAPI clients declared by {@link EnableTestWeb.OpenApi}: API proxies, generated
 * {@code ApiClient} beans and the {@code RestTemplate}s they use.
 */
@Configuration
@ConditionalOnClass(RestTemplate.class)
public class OpenApiConfig implements BeanDefinitionRegistryPostProcessor, BeanFactoryAware {
    private BeanFactory beanFactory;
    private BeanDefinitionRegistry registry;
    private boolean embedded;

    @Override
    public void setBeanFactory(@NonNull BeanFactory beanFactory) throws BeansException {
        this.beanFactory = beanFactory;
    }

    @Bean
    TestSetupModule openApiTestSetupModule() {
        return new TestSetupModule().addSubTypes(SpringErrorDto.class);
    }

    @Override
    public void postProcessBeanDefinitionRegistry(@NonNull BeanDefinitionRegistry registry) throws BeansException {
        this.registry = registry;
        WebTestSettings settings = beanFactory.getBean(WebTestSettings.class);
        embedded = settings.embedded();

        List<EnableTestWeb.OpenApi> openApis = settings.openApis();
        OpenApiApiRegistrar apiRegistrar = new OpenApiApiRegistrar(registry, embedded);
        for (EnableTestWeb.OpenApi openApi : openApis) {
            String beanName = OpenApiBeanNames.apiBeanName(openApi);
            String apiClientBeanName = OpenApiBeanNames.apiClientBeanName(beanName);
            String restTemplateBeanName = OpenApiBeanNames.restTemplateBeanName(openApi, beanName);
            apiRegistrar.register(openApi, beanName, apiClientBeanName, restTemplateBeanName);
            registerExternalRestTemplate(openApi, restTemplateBeanName);
        }

        if (!openApis.isEmpty()) {
            registry.registerBeanDefinition(OpenApiBeanNames.API_FACTORY, new RootBeanDefinition(ApiFactory.class));

            if (!embedded) {
                BeanDefinition requestFactory = BeanDefinitionBuilder
                        .genericBeanDefinition(MockMvcClientHttpRequestMultipartFactory.class)
                        .addConstructorArgReference("mockMvc")
                        .getBeanDefinition();
                registry.registerBeanDefinition(OpenApiBeanNames.MOCK_MVC_REQUEST_FACTORY, requestFactory);
            }
        }
    }

    private void registerExternalRestTemplate(EnableTestWeb.OpenApi openApi, String restTemplateBeanName) {
        if (!StringUtils.hasText(openApi.restTemplateBeanName()) || embedded) {
            return;
        }
        registry.getBeanDefinition(restTemplateBeanName).getPropertyValues().addPropertyValue("requestFactory",
                new RuntimeBeanReference(OpenApiBeanNames.MOCK_MVC_REQUEST_FACTORY));
    }

    @Override
    public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) throws BeansException {
    }

    /**
     * Registers default {@code RestTemplate} beans for OpenAPI clients that do not reference an
     * existing template. Templates are built through {@link TestRestTemplates}, so
     * {@link org.springframework.boot.web.client.RestTemplateCustomizer} beans from the context
     * are applied automatically.
     */
    @TestConfiguration
    public static class RestTemplateConfig implements BeanFactoryPostProcessor {

        @Override
        public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) throws BeansException {
            List<EnableTestWeb.OpenApi> openApis = beanFactory.getBean(WebTestSettings.class).openApis();
            if (openApis.isEmpty()) {
                return;
            }
            String factoryBean = beanFactory.getBeanNamesForType(TestRestTemplates.class)[0];
            for (EnableTestWeb.OpenApi openApi : openApis) {
                if (StringUtils.hasText(openApi.restTemplateBeanName())) {
                    continue;
                }
                TestRestTemplateDefinition.register((BeanDefinitionRegistry) beanFactory, factoryBean,
                        OpenApiBeanNames.apiBeanName(openApi) + "_RestTemplate", "");
            }
        }
    }
}
