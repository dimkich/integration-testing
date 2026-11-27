package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.web.EnableTestWeb;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.lang.NonNull;

import java.util.List;

/**
 * Reads {@link EnableTestWeb} from the test class and registers an immutable
 * {@link WebTestSettings} bean. The registrar runs before the bean definition post-processors,
 * so every web configuration class can use the settings without a static JUnit holder.
 */
public class WebTestRegistrar implements ImportBeanDefinitionRegistrar {
    /**
     * Bean name of the settings bean.
     */
    public static final String SETTINGS_BEAN_NAME = "webTestSettings";

    @Override
    public void registerBeanDefinitions(AnnotationMetadata metadata, @NonNull BeanDefinitionRegistry registry) {
        MergedAnnotation<EnableTestWeb> annotation = metadata.getAnnotations().get(EnableTestWeb.class);
        EnableTestWeb enableTestWeb = annotation.synthesize();
        MergedAnnotation<SpringBootTest> springBootTest = metadata.getAnnotations().get(SpringBootTest.class);
        SpringBootTest.WebEnvironment environment = springBootTest.isPresent()
                ? springBootTest.getValue("webEnvironment", SpringBootTest.WebEnvironment.class)
                        .orElse(SpringBootTest.WebEnvironment.MOCK)
                : SpringBootTest.WebEnvironment.MOCK;
        boolean embedded = environment.isEmbedded();
        WebTestSettings settings = new WebTestSettings(
                List.of(enableTestWeb.openApis()),
                List.of(enableTestWeb.restTemplates()),
                List.of(enableTestWeb.httpClients()),
                embedded);
        registry.registerBeanDefinition(SETTINGS_BEAN_NAME,
                BeanDefinitionBuilder.genericBeanDefinition(WebTestSettings.class, () -> settings)
                        .getBeanDefinition());
    }
}
