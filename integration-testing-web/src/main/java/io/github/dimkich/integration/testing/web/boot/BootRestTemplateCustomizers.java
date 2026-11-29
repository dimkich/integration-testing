package io.github.dimkich.integration.testing.web.boot;

import io.github.dimkich.integration.testing.web.client.TestRestTemplateCustomizer;
import lombok.experimental.UtilityClass;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Adapts Spring Boot {@code RestTemplateCustomizer} beans to {@link TestRestTemplateCustomizer}.
 * <p>
 * The interface lives in {@code org.springframework.boot.web.client} on Spring Boot 3 and in
 * {@code org.springframework.boot.restclient} on Spring Boot 4. Both versions have the same
 * {@code customize(RestTemplate)} method, so beans are looked up by name and invoked reflectively.
 */
@UtilityClass
public final class BootRestTemplateCustomizers {
    private static final String BOOT3_TYPE = "org.springframework.boot.web.client.RestTemplateCustomizer";
    private static final String BOOT4_TYPE = "org.springframework.boot.restclient.RestTemplateCustomizer";

    /**
     * Resolves customizer beans of the active Spring Boot line.
     *
     * @param beanFactory bean factory that owns the customizer beans
     * @return customizers in bean order, or an empty list when the line has no such type
     */
    public static List<TestRestTemplateCustomizer> resolve(ListableBeanFactory beanFactory) {
        Class<?> type = BootClassResolver.resolve(BOOT3_TYPE, BOOT4_TYPE);
        if (type == null) {
            return List.of();
        }
        Method customize = ReflectionUtils.findMethod(type, "customize", RestTemplate.class);
        if (customize == null) {
            return List.of();
        }
        return beanFactory.getBeanProvider(type).orderedStream()
                .map(bean -> (TestRestTemplateCustomizer) restTemplate ->
                        ReflectionUtils.invokeMethod(customize, bean, restTemplate))
                .toList();
    }
}
