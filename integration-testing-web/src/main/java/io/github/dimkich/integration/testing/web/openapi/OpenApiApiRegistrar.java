package io.github.dimkich.integration.testing.web.openapi;

import io.github.dimkich.integration.testing.web.EnableTestWeb;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;

import java.util.function.Supplier;

/**
 * Registers the API proxy and the {@code ApiClient} of one {@link EnableTestWeb.OpenApi}
 * declaration.
 */
@RequiredArgsConstructor
final class OpenApiApiRegistrar {
    private final BeanDefinitionRegistry registry;
    private final boolean embedded;

    /**
     * Registers the API beans of one declaration.
     *
     * @param openApi              API declaration
     * @param beanName             API bean name
     * @param apiClientBeanName    client bean name
     * @param restTemplateBeanName template bean name
     */
    void register(EnableTestWeb.OpenApi openApi, String beanName, String apiClientBeanName,
                  String restTemplateBeanName) {
        registerApi(openApi, beanName, apiClientBeanName, restTemplateBeanName);
        registerApiClient(openApi, restTemplateBeanName, apiClientBeanName);
    }

    private void registerApi(EnableTestWeb.OpenApi openApi, String beanName, String apiClientBeanName,
                             String restTemplateBeanName) {
        BeanDefinitionBuilder builder = BeanDefinitionBuilder.genericBeanDefinition(openApi.apiClass())
                .setLazyInit(true)
                .addConstructorArgReference(apiClientBeanName);
        registry.registerBeanDefinition(beanName + "_NoProxy", builder.getBeanDefinition());

        builder = BeanDefinitionBuilder.genericBeanDefinition(openApi.apiClass())
                .setLazyInit(true)
                .setFactoryMethodOnBean("createOpenApi", OpenApiBeanNames.API_FACTORY)
                .addConstructorArgReference(beanName + "_NoProxy")
                .addConstructorArgReference(restTemplateBeanName)
                .addConstructorArgValue(openApi.errorResponseClass());
        registry.registerBeanDefinition(beanName, builder.getBeanDefinition());
    }

    private void registerApiClient(EnableTestWeb.OpenApi openApi, String restTemplateBeanName,
                                   String apiClientBeanName) {
        BeanDefinition definition = BeanDefinitionBuilder.genericBeanDefinition(ApiClientFactory.class)
                .setLazyInit(true)
                .addConstructorArgValue(OpenApiBeanNames.apiClientClass(openApi))
                .addConstructorArgReference(restTemplateBeanName)
                .addConstructorArgValue((Supplier<String>) openApi::basePath)
                .addConstructorArgValue(embedded)
                .getBeanDefinition();
        registry.registerBeanDefinition(apiClientBeanName, definition);
    }
}
