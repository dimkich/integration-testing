package io.github.dimkich.integration.testing.web.boot;

import lombok.experimental.UtilityClass;
import org.springframework.util.ClassUtils;

/**
 * Resolves a class that moved between Spring Boot lines by trying several fully qualified names.
 * <p>
 * Spring Boot 3 and 4 keep some web test and web client APIs in different packages. Main code
 * references them only by name, so a single artifact can run on both lines.
 */
@UtilityClass
public final class BootClassResolver {

    /**
     * Resolves the first present class.
     *
     * @param classNames fully qualified class names in the order they should be tried
     * @return the resolved class, or {@code null} when none is present
     */
    public static Class<?> resolve(String... classNames) {
        return resolve(ClassUtils.getDefaultClassLoader(), classNames);
    }

    /**
     * Resolves the first present class using the given class loader.
     *
     * @param classLoader class loader to use, may be {@code null} for the default one
     * @param classNames  fully qualified class names in the order they should be tried
     * @return the resolved class, or {@code null} when none is present
     */
    public static Class<?> resolve(ClassLoader classLoader, String... classNames) {
        ClassLoader loader = classLoader == null ? ClassUtils.getDefaultClassLoader() : classLoader;
        for (String className : classNames) {
            if (ClassUtils.isPresent(className, loader)) {
                return ClassUtils.resolveClassName(className, loader);
            }
        }
        return null;
    }
}
