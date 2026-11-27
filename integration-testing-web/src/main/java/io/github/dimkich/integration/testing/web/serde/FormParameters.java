package io.github.dimkich.integration.testing.web.serde;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import lombok.experimental.UtilityClass;
import org.springframework.lang.NonNull;

import java.lang.reflect.Array;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Parsing, encoding and target conversion of {@code application/x-www-form-urlencoded} data.
 * Parameter values are always decoded and encoded as UTF-8.
 */
@UtilityClass
final class FormParameters {
    static LinkedMultiValueMapStringString parse(@NonNull ByteBuffer input) {
        byte[] bytes = TestSerdeConverter.toByteArray(input);
        return parse(new String(Objects.requireNonNull(bytes), StandardCharsets.UTF_8));
    }

    static LinkedMultiValueMapStringString parse(String body) {
        LinkedMultiValueMapStringString result = new LinkedMultiValueMapStringString();
        if (body.isEmpty()) {
            return result;
        }
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String name = separator < 0 ? pair : pair.substring(0, separator);
            String value = separator < 0 ? "" : pair.substring(separator + 1);
            result.add(decode(name), decode(value));
        }
        return result;
    }

    static String encode(LinkedMultiValueMapStringString form) {
        StringBuilder builder = new StringBuilder();
        form.forEach((name, values) -> {
            if (values == null || values.isEmpty()) {
                append(builder, name, "");
                return;
            }
            for (String value : values) {
                append(builder, name, value);
            }
        });
        return builder.toString();
    }

    static Map<String, Object> plainMap(LinkedMultiValueMapStringString form) {
        Map<String, Object> result = new LinkedHashMap<>();
        form.forEach((name, values) -> {
            if (values == null || values.isEmpty()) {
                result.put(name, null);
            } else if (values.size() == 1) {
                result.put(name, values.get(0));
            } else {
                result.put(name, values);
            }
        });
        return result;
    }

    static ObjectNode toTree(LinkedMultiValueMapStringString form) {
        ObjectNode root = JsonNodeFactory.instance.objectNode();
        form.forEach((name, values) -> {
            if (values == null || values.isEmpty()) {
                set(root, name, JsonNodeFactory.instance.nullNode());
            } else if (values.size() == 1) {
                set(root, name, JsonNodeFactory.instance.textNode(values.get(0)));
            } else {
                ArrayNode array = JsonNodeFactory.instance.arrayNode();
                values.forEach(array::add);
                set(root, name, array);
            }
        });
        return root;
    }

    static LinkedMultiValueMapStringString fromTree(JsonNode node) {
        LinkedMultiValueMapStringString form = new LinkedMultiValueMapStringString();
        flatten("", node, form);
        return form;
    }

    static Class<?> rawType(Type type) {
        if (type instanceof Class<?> cls) {
            return cls;
        }
        if (type instanceof ParameterizedType parameterized && parameterized.getRawType() instanceof Class<?> cls) {
            return cls;
        }
        return null;
    }

    private static void set(ObjectNode root, String path, JsonNode value) {
        String[] parts = path.split("\\.");
        ObjectNode current = root;
        for (int i = 0; i < parts.length - 1; i++) {
            JsonNode child = current.get(parts[i]);
            if (child == null) {
                ObjectNode next = JsonNodeFactory.instance.objectNode();
                current.set(parts[i], next);
                current = next;
            } else if (child instanceof ObjectNode object) {
                current = object;
            } else {
                throw new IllegalArgumentException("Conflicting form parameter path: " + path);
            }
        }
        current.set(parts[parts.length - 1], value);
    }

    private static void flatten(String prefix, JsonNode node, LinkedMultiValueMapStringString form) {
        if (node == null || node.isNull()) {
            if (!prefix.isEmpty()) {
                form.add(prefix, "");
            }
            return;
        }
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> flatten(
                    prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey(), entry.getValue(), form));
            return;
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                flatten(prefix, item, form);
            }
            return;
        }
        form.add(prefix, node.asText());
    }

    static void add(LinkedMultiValueMapStringString form, String name, Object value) {
        if (value instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                add(form, name, item);
            }
            return;
        }
        if (value != null && value.getClass().isArray()) {
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) {
                add(form, name, Array.get(value, i));
            }
            return;
        }
        form.add(name, value == null ? "" : String.valueOf(value));
    }

    private static void append(StringBuilder builder, String name, String value) {
        if (!builder.isEmpty()) {
            builder.append('&');
        }
        builder.append(encodeComponent(name)).append('=').append(encodeComponent(value));
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String encodeComponent(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
