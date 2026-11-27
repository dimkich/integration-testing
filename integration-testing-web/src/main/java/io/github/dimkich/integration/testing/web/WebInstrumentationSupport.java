package io.github.dimkich.integration.testing.web;

import lombok.experimental.UtilityClass;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AnnotatedElementUtils;

/**
 * Web-specific applicability check of instrumentation plugins.
 * <p>
 * Hook installation is shared with other modules and provided by
 * {@link io.github.dimkich.integration.testing.execution.hook.MethodHookSupport}.
 */
@UtilityClass
public class WebInstrumentationSupport {

    /**
     * Checks that the test declares the test HTTP client, runs an embedded servlet environment and
     * that the required framework class is present.
     *
     * @param testClass     test class
     * @param requiredClass class that must be present on the classpath
     * @return {@code true} when the plugin should be applied
     */
    public static boolean isApplicable(Class<?> testClass, String requiredClass) {
        EnableTestWeb enableTestWeb = AnnotatedElementUtils.findMergedAnnotation(testClass, EnableTestWeb.class);
        if (enableTestWeb == null || enableTestWeb.httpClients().length == 0) {
            return false;
        }
        SpringBootTest springBootTest = AnnotatedElementUtils.findMergedAnnotation(testClass, SpringBootTest.class);
        if (springBootTest == null || !springBootTest.webEnvironment().isEmbedded()) {
            return false;
        }
        try {
            Class.forName(requiredClass, false, testClass.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
