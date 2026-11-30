package io.github.dimkich.integration.testing.web.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dimkich.integration.testing.web.boot.BootClassResolver;
import io.github.dimkich.integration.testing.web.boot.BootHttpHeaders;
import lombok.SneakyThrows;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.http.converter.GenericHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.http.MockHttpOutputMessage;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.util.MultiValueMap;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Encodes request bodies and decodes response bodies with Spring {@code HttpMessageConverter}s.
 * The same converters are used in the real and in the {@code MOCK} transport, so multipart and
 * form bodies behave identically in both environments.
 */
final class HttpMessageCodec {
    private final List<HttpMessageConverter<?>> converters;

    HttpMessageCodec(ObjectMapper objectMapper) {
        this.converters = createConverters(objectMapper);
    }

    /**
     * Serializes a request body and updates the content type of the request headers.
     *
     * @param body    request body, may be {@code null}
     * @param headers mutable request headers
     * @return encoded body, or {@code null} for an absent request body
     */
    byte[] encode(Object body, HttpHeaders headers) {
        if (body == null) {
            return null;
        }
        MediaType contentType = headers.getContentType();
        if (contentType == null) {
            contentType = inferContentType(body);
        }
        MockHttpOutputMessage output = new MockHttpOutputMessage();
        HttpMessageConverter<?> converter = findWriter(body.getClass(), contentType);
        writeBody(converter, body, contentType, output);
        HttpHeaders produced = output.getHeaders();
        if (produced.getContentType() != null) {
            headers.setContentType(produced.getContentType());
        }
        return output.getBodyAsBytes();
    }

    /**
     * Decodes a response body.
     *
     * @param body      raw response body
     * @param headers   response headers
     * @param status    HTTP status used for converter error messages
     * @param bodyType  expected body type, may be {@code null} for an absent body
     * @param bodyClass resolved raw class, may be {@code null}
     * @param <T>       response body type
     * @return decoded body or {@code null}
     */
    <T> T decode(byte[] body, HttpHeaders headers, HttpStatusCode status, Type bodyType, Class<T> bodyClass) {
        if (bodyType == null || bodyType == Void.class) {
            return null;
        }
        MediaType contentType = headers.getContentType();
        MockClientHttpResponse response = new MockClientHttpResponse(body, status);
        BootHttpHeaders.copy(headers, response.getHeaders());
        Class<?> targetClass = bodyClass == null ? rawClass(bodyType) : bodyClass;
        HttpMessageConverter<?> converter = findReader(bodyType, targetClass, contentType);
        return readBody(converter, bodyType, targetClass, response);
    }

    @SuppressWarnings("unchecked")
    private void writeBody(HttpMessageConverter<?> converter, Object body, MediaType contentType,
                           MockHttpOutputMessage output) {
        try {
            ((HttpMessageConverter<Object>) converter).write(body, contentType, output);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to serialize request body as " + contentType, e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private <T> T readBody(HttpMessageConverter<?> converter, Type bodyType, Class<?> targetClass,
                           MockClientHttpResponse response) {
        try {
            if (converter instanceof GenericHttpMessageConverter<?> generic) {
                return (T) generic.read(bodyType, targetClass, response);
            }
            return (T) ((HttpMessageConverter) converter).read(targetClass, response);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read response body as " + targetClass.getName(), e);
        }
    }

    private HttpMessageConverter<?> findWriter(Class<?> bodyClass, MediaType contentType) {
        for (HttpMessageConverter<?> converter : converters) {
            if (converter.canWrite(bodyClass, contentType)) {
                return converter;
            }
        }
        throw new IllegalStateException("No HttpMessageConverter for " + bodyClass.getName()
                + " and " + contentType);
    }

    private HttpMessageConverter<?> findReader(Type bodyType, Class<?> targetClass, MediaType contentType) {
        for (HttpMessageConverter<?> converter : converters) {
            if (converter instanceof GenericHttpMessageConverter<?> generic) {
                if (generic.canRead(bodyType, targetClass, contentType)) {
                    return converter;
                }
            } else if (converter.canRead(targetClass, contentType)) {
                return converter;
            }
        }
        throw new IllegalStateException("No HttpMessageConverter for " + targetClass.getName()
                + " and " + contentType);
    }

    private MediaType inferContentType(Object body) {
        if (body instanceof MultiValueMap<?, ?>) {
            return MediaType.APPLICATION_FORM_URLENCODED;
        }
        if (body instanceof CharSequence) {
            return new MediaType("text", "plain", StandardCharsets.UTF_8);
        }
        if (body instanceof byte[] || body instanceof Resource) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        return MediaType.APPLICATION_JSON;
    }

    private static Class<?> rawClass(Type type) {
        if (type instanceof Class<?> cls) {
            return cls;
        }
        if (type instanceof java.lang.reflect.ParameterizedType parameterized
                && parameterized.getRawType() instanceof Class<?> cls) {
            return cls;
        }
        return Object.class;
    }

    private static List<HttpMessageConverter<?>> createConverters(ObjectMapper objectMapper) {
        List<HttpMessageConverter<?>> list = new ArrayList<>();
        list.add(new ByteArrayHttpMessageConverter());
        list.add(new StringHttpMessageConverter(StandardCharsets.UTF_8));
        list.add(new FormHttpMessageConverter());
        addMultipartConverter(list);
        MappingJackson2HttpMessageConverter jackson = new MappingJackson2HttpMessageConverter(objectMapper);
        jackson.setDefaultCharset(StandardCharsets.UTF_8);
        list.add(jackson);
        return list;
    }

    /**
     * Since Spring Framework 7.1 multipart bodies use a dedicated converter instead of
     * {@link FormHttpMessageConverter}. The class is absent on older lines, so it is resolved by name.
     */
    @SneakyThrows
    private static void addMultipartConverter(List<HttpMessageConverter<?>> list) {
        Class<?> type = BootClassResolver.resolve(
                "org.springframework.http.converter.multipart.MultipartHttpMessageConverter");
        if (type != null) {
            list.add((HttpMessageConverter<?>) type.getDeclaredConstructor().newInstance());
        }
    }
}
