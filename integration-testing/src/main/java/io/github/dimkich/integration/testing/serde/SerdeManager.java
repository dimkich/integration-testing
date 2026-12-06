package io.github.dimkich.integration.testing.serde;

import io.github.dimkich.integration.testing.serde.codec.ConverterSerdeCodec;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.Nullable;

import java.nio.ByteBuffer;

/**
 * Facade of the serde subsystem for modules: resolves a converter from the configuration
 * ({@link #resolve}), adapts an already available source ({@link #adapt}) or assembles a
 * bidirectional codec from two resolved directions ({@code resolveCodec}), decorating the
 * result in all cases.
 *
 * <p>A ready source wins over the configuration; a missing converter is an error. Modules should
 * depend only on this class, not on the managers directly.
 */
@RequiredArgsConstructor
public class SerdeManager {

    private final ConverterManager converterManager;
    private final AdapterManager adapterManager;
    private final DecoratorManager decoratorManager;

    /**
     * Resolves a converter from the configuration: validates the configuration and fails when
     * nothing can be resolved.
     *
     * @param props        serde configuration
     * @param inputClass   requested input type
     * @param outputClass  requested output type
     * @param contextClass requested context type
     * @param role         requested component role, or {@code null} for a universal one
     * @throws IllegalArgumentException if {@code props} is {@code null} or nothing can be resolved
     */
    public <I, O, C extends TestSerdeContext> TestSerdeConverter<I, O, C> resolve(
            TestSerdeProperties props, Class<I> inputClass, Class<O> outputClass,
            Class<C> contextClass, @Nullable ComponentRole role) {

        if (props == null) {
            throw new IllegalArgumentException("Serde configuration must not be null");
        }
        SerdeRoleCollector.validate(props, role == null ? "serde" : "serde." + role.name());
        return converterManager.resolve(inputClass, outputClass, contextClass, props, role);
    }

    /**
     * Resolves a bidirectional codec from the configuration for the standard context. Both
     * directions are resolved by the same serde pipeline, so the serializer and the deserializer
     * of a component always share one configuration.
     *
     * @param props      serde configuration
     * @param valueClass Java value type of the codec
     * @param role       requested component role, or {@code null} for a universal one
     * @param <V>        Java value type
     * @return the resolved codec
     * @throws IllegalArgumentException if {@code props} is {@code null} or a direction cannot be resolved
     */
    public <V> SerdeCodec<V, TestSerdeContext> resolveCodec(
            TestSerdeProperties props, Class<V> valueClass, @Nullable ComponentRole role) {
        return resolveCodec(props, valueClass, TestSerdeContext.class, role);
    }

    /**
     * Resolves a bidirectional codec from the configuration with a platform-specific context.
     * Both directions are resolved by the same serde pipeline and with the same component role,
     * so the serializer and the deserializer of a component always share one configuration.
     *
     * @param props        serde configuration
     * @param valueClass   Java value type of the codec
     * @param contextClass requested context type
     * @param role         requested component role, or {@code null} for a universal one
     * @param <V>          Java value type
     * @param <C>          serialization context type
     * @return the resolved codec
     * @throws IllegalArgumentException if {@code props} is {@code null} or a direction cannot be resolved
     */
    public <V, C extends TestSerdeContext> SerdeCodec<V, C> resolveCodec(
            TestSerdeProperties props, Class<V> valueClass, Class<C> contextClass,
            @Nullable ComponentRole role) {
        return new ConverterSerdeCodec<>(
                resolve(props, valueClass, ByteBuffer.class, contextClass, role),
                resolve(props, ByteBuffer.class, valueClass, contextClass, role));
    }

    /**
     * Adapts an already available source to a converter of the requested types and applies the
     * matching decorators.
     *
     * @param source       ready source object
     * @param props        serde configuration
     * @param inputClass   requested input type
     * @param outputClass  requested output type
     * @param contextClass requested context type
     * @param role         requested component role, or {@code null} for a universal one
     * @throws IllegalArgumentException if {@code props} is {@code null} or no adapter matches
     */
    public <I, O, C extends TestSerdeContext> TestSerdeConverter<I, O, C> adapt(
            Object source, TestSerdeProperties props, Class<I> inputClass, Class<O> outputClass,
            Class<C> contextClass, @Nullable ComponentRole role) {

        if (props == null) {
            throw new IllegalArgumentException("Serde configuration must not be null");
        }
        SerdeRoleCollector.validate(props, role == null ? "serde" : "serde." + role.name());
        return decoratorManager.decorate(
                adapterManager.adapt(source, props, inputClass, outputClass, contextClass, role), props,
                inputClass, outputClass, contextClass);
    }
}
