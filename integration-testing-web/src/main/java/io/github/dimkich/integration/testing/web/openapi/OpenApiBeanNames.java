package io.github.dimkich.integration.testing.web.openapi;

import io.github.dimkich.integration.testing.web.EnableTestWeb;
import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;

import java.lang.reflect.Constructor;

/**
 * Resolves bean names and the generated {@code ApiClient} class of an
 * {@link EnableTestWeb.OpenApi} declaration.
 */
@UtilityClass
final class OpenApiBeanNames {
    static final String API_FACTORY = "apiFactory";
    static final String MOCK_MVC_REQUEST_FACTORY = "mockMvcClientHttpRequestMultipartFactory";

    /**
     * Returns the API bean name of a declaration.
     *
     * @param openApi API declaration
     * @return configured name or the decapitalized simple class name
     */
    static String apiBeanName(EnableTestWeb.OpenApi openApi) {
        if (StringUtils.hasText(openApi.beanName())) {
            return openApi.beanName();
        }
        String simpleName = openApi.apiClass().getSimpleName();
        return Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1);
    }

    /**
     * Returns the {@code ApiClient} bean name of an API bean.
     *
     * @param apiBeanName API bean name
     * @return client bean name
     */
    static String apiClientBeanName(String apiBeanName) {
        return apiBeanName + "_ApiClient";
    }

    /**
     * Returns the {@code RestTemplate} bean name used by an API declaration.
     *
     * @param openApi     API declaration
     * @param apiBeanName API bean name
     * @return explicit template name or the default name of the API
     */
    static String restTemplateBeanName(EnableTestWeb.OpenApi openApi, String apiBeanName) {
        return StringUtils.hasText(openApi.restTemplateBeanName())
                ? openApi.restTemplateBeanName()
                : apiBeanName + "_RestTemplate";
    }

    /**
     * Finds the {@code ApiClient} class accepted by the API constructor.
     *
     * @param openApi API declaration
     * @return class of the single constructor parameter
     * @throws IllegalStateException when the API has no constructor with one parameter
     */
    static Class<?> apiClientClass(EnableTestWeb.OpenApi openApi) {
        for (Constructor<?> constructor : openApi.apiClass().getConstructors()) {
            if (constructor.getParameterCount() == 1) {
                return constructor.getParameterTypes()[0];
            }
        }
        throw new IllegalStateException("Unable to find constructor with ApiClient param in class "
                + openApi.apiClass().getName());
    }
}
