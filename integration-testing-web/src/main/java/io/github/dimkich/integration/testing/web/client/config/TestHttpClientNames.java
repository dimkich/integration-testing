package io.github.dimkich.integration.testing.web.client.config;

import io.github.dimkich.integration.testing.web.EnableTestWeb;
import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Resolves bean names of {@link EnableTestWeb.HttpClient} declarations.
 */
@UtilityClass
final class TestHttpClientNames {
    /**
     * Bean name of a client declared without an explicit name.
     */
    static final String DEFAULT_BEAN_NAME = "testHttpClient";

    /**
     * Returns bean names of the declarations in declaration order.
     *
     * @param declarations client declarations
     * @return client bean names
     * @throws IllegalStateException when two declarations resolve to the same bean name
     */
    static List<String> resolve(List<EnableTestWeb.HttpClient> declarations) {
        List<String> names = new ArrayList<>();
        Set<String> unique = new LinkedHashSet<>();
        for (EnableTestWeb.HttpClient declaration : declarations) {
            String name = nameOf(declaration);
            if (!unique.add(name)) {
                throw new IllegalStateException("Duplicate @EnableTestWeb.HttpClient beanName ["
                        + name + "]");
            }
            names.add(name);
        }
        return names;
    }

    /**
     * Finds the declaration with the given bean name.
     *
     * @param declarations client declarations
     * @param beanName     resolved bean name
     * @return matching declaration
     * @throws IllegalStateException when the declaration is missing
     */
    static EnableTestWeb.HttpClient find(List<EnableTestWeb.HttpClient> declarations, String beanName) {
        return declarations.stream()
                .filter(declaration -> nameOf(declaration).equals(beanName))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "No @EnableTestWeb.HttpClient declaration with beanName [" + beanName + "]"));
    }

    /**
     * Returns the resolved bean name of a declaration.
     *
     * @param declaration client declaration
     * @return client bean name
     */
    static String nameOf(EnableTestWeb.HttpClient declaration) {
        return StringUtils.hasText(declaration.beanName())
                ? declaration.beanName() : DEFAULT_BEAN_NAME;
    }
}
