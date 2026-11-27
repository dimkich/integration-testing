package io.github.dimkich.integration.testing.web.openapi;

import io.github.dimkich.integration.testing.web.client.WebBaseUris;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.lang.NonNull;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URI;
import java.util.function.Supplier;

/**
 * Creates an {@code ApiClient} of a generated OpenAPI client.
 * <p>
 * The configured base URL is taken from a {@link Supplier}, so it stays a plain object in the
 * bean definition. {@code PropertySourcesPlaceholderConfigurer} resolves placeholders in string
 * bean definition values during refresh, when the embedded server port is not known yet. The
 * supplier is called when the client is created, and only then are placeholders resolved: the
 * API beans are lazy, so this happens after the embedded server has started.
 */
@RequiredArgsConstructor
public class ApiClientFactory implements FactoryBean<Object>, ApplicationContextAware {
    private final Class<?> apiClientClass;
    private final RestTemplate restTemplate;
    private final Supplier<String> basePath;
    private final boolean embedded;

    private ApplicationContext applicationContext;

    @Override
    public void setApplicationContext(@NonNull ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    @SneakyThrows
    public Object getObject() {
        Object client = constructor().newInstance(restTemplate);
        basePathSetter().invoke(client, resolveBasePath());
        return client;
    }

    @Override
    public Class<?> getObjectType() {
        return apiClientClass;
    }

    private Constructor<?> constructor() throws NoSuchMethodException {
        return apiClientClass.getConstructor(RestTemplate.class);
    }

    private Method basePathSetter() throws NoSuchMethodException {
        return apiClientClass.getMethod("setBasePath", String.class);
    }

    private String resolveBasePath() {
        URI base = WebBaseUris.resolveRequired(basePath.get(), embedded,
                applicationContext.getEnvironment(), "OpenAPI client");
        return base.toString();
    }
}
