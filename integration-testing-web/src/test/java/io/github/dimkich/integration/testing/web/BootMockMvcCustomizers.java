package io.github.dimkich.integration.testing.web;

import io.github.dimkich.integration.testing.web.boot.BootClassResolver;
import lombok.experimental.UtilityClass;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;

/**
 * Applies {@code MockMvcBuilderCustomizer} beans of the active Spring Boot line. The interface
 * lives in different packages on Spring Boot 3 and 4, so it is looked up by name.
 */
@UtilityClass
final class BootMockMvcCustomizers {
    private static final String BOOT3_TYPE =
            "org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer";
    private static final String BOOT4_TYPE =
            "org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer";
    private static final String[] TYPES = {BOOT3_TYPE, BOOT4_TYPE};

    /**
     * Applies all customizers found in the bean factory.
     *
     * @param builder     MockMvc builder to customize
     * @param beanFactory bean factory that owns the customizer beans
     * @return number of applied customizers
     */
    static int applyAll(ConfigurableMockMvcBuilder<?> builder, ListableBeanFactory beanFactory) {
        int applied = 0;
        for (String typeName : TYPES) {
            Class<?> type = BootClassResolver.resolve(typeName);
            if (type == null) {
                continue;
            }
            Method customize = ReflectionUtils.findMethod(type, "customize", ConfigurableMockMvcBuilder.class);
            if (customize == null) {
                continue;
            }
            for (Object customizer : beanFactory.getBeanProvider(type).orderedStream().toList()) {
                ReflectionUtils.invokeMethod(customize, customizer, builder);
                applied++;
            }
        }
        return applied;
    }
}
