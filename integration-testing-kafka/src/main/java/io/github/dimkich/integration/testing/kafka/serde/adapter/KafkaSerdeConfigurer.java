package io.github.dimkich.integration.testing.kafka.serde.adapter;

import lombok.experimental.UtilityClass;
import org.apache.kafka.common.Configurable;
import org.apache.kafka.common.serialization.Deserializer;
import org.apache.kafka.common.serialization.Serde;
import org.apache.kafka.common.serialization.Serializer;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Configures native Kafka serde sources created from a fully qualified class name.
 *
 * <p>The configuration map comes from the {@code properties} field of the serde configuration
 * and is passed to the source via its {@code configure} contract: Kafka
 * {@link Serializer}, {@link Deserializer} and {@link Serde} receive the key flag, while
 * {@link Configurable} and other sources with a single-argument {@code configure(Map)} method
 * receive only the map. A {@code beanRef} source is owned by the application and is never
 * reconfigured, and a named provider configures its own source.
 */
@UtilityClass
public class KafkaSerdeConfigurer {

    /**
     * Configures the source when it was created from a fully qualified class name and the
     * configuration explicitly defines {@code properties}.
     *
     * @param source     native serde source
     * @param properties configured serializer/deserializer properties, may be {@code null}
     * @param type       configured source type
     * @param beanRef    configured bean reference
     * @param isKey      whether the source is used for a record key
     */
    public static void configure(Object source, Map<String, Object> properties, String type, String beanRef,
                                 boolean isKey) {
        if (properties == null || StringUtils.hasText(beanRef) || !StringUtils.hasText(type)
                || !type.contains(".")) {
            return;
        }
        Map<String, Object> configs = new HashMap<>();
        flattenProperties("", properties, configs);
        configureSource(source, configs, isKey);
    }

    private static void flattenProperties(String prefix, Map<?, ?> source, Map<String, Object> target) {
        source.forEach((key, value) -> {
            String fullKey = prefix.isEmpty() ? String.valueOf(key) : prefix + "." + key;
            if (value instanceof Map<?, ?> nested) {
                flattenProperties(fullKey, nested, target);
            } else {
                target.put(fullKey, value);
            }
        });
    }

    private static void configureSource(Object source, Map<String, Object> configs, boolean isKey) {
        if (source instanceof Serde<?> serde) {
            serde.configure(configs, isKey);
            return;
        }
        if (source instanceof Serializer<?> serializer) {
            serializer.configure(configs, isKey);
            return;
        }
        if (source instanceof Deserializer<?> deserializer) {
            deserializer.configure(configs, isKey);
            return;
        }
        if (source instanceof Configurable configurable) {
            configurable.configure(configs);
            return;
        }
        Method configure = ReflectionUtils.findMethod(source.getClass(), "configure", Map.class);
        if (configure != null) {
            ReflectionUtils.makeAccessible(configure);
            ReflectionUtils.invokeMethod(configure, source, configs);
        }
    }
}
