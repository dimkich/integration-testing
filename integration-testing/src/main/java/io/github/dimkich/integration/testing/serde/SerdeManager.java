package io.github.dimkich.integration.testing.serde;

import io.github.dimkich.integration.testing.serde.codec.ConverterSerdeCodec;
import io.github.dimkich.integration.testing.serde.codec.SerdeCodec;
import lombok.Getter;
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
 *
 * <p>For a requested {@code Object -> ByteBuffer} converter a {@code byte[]} or {@code ByteBuffer}
 * input is treated as already serialized bytes and returned as the binary side directly, bypassing
 * providers and decorators (including the binary envelope). A {@code byte[]} is wrapped without
 * copying, a {@code ByteBuffer} is duplicated, and {@code null} still goes to the resolved
 * converter as a tombstone.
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
     * <p>For {@code Object -> ByteBuffer} the returned converter passes {@code byte[]} and
     * {@code ByteBuffer} inputs straight to the binary side without providers or decorators.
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
        TestSerdeConverter<I, O, C> converter =
                converterManager.resolve(inputClass, outputClass, contextClass, props, role);
        return rawBinaryAware(converter, inputClass, outputClass, contextClass);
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
     * <p>For {@code Object -> ByteBuffer} the returned converter passes {@code byte[]} and
     * {@code ByteBuffer} inputs straight to the binary side without the adapter or decorators.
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
        TestSerdeConverter<I, O, C> converter = decoratorManager.decorate(
                adapterManager.adapt(source, props, inputClass, outputClass, contextClass, role), props,
                inputClass, outputClass, contextClass);
        return rawBinaryAware(converter, inputClass, outputClass, contextClass);
    }

    private static <I, O, C extends TestSerdeContext> TestSerdeConverter<I, O, C> rawBinaryAware(
            TestSerdeConverter<I, O, C> delegate,
            Class<I> inputClass, Class<O> outputClass, Class<C> contextClass) {

        if (Object.class == inputClass && ByteBuffer.class == outputClass) {
            TestSerdeConverter<Object, ByteBuffer, C> binaryDelegate =
                    TestSerdeConverter.uncheckedCast(delegate);
            return TestSerdeConverter.uncheckedCast(
                    new RawBinaryAwareConverter<>(binaryDelegate, contextClass));
        }
        return delegate;
    }

    @Getter
    @RequiredArgsConstructor
    static final class RawBinaryAwareConverter<C extends TestSerdeContext>
            implements TestSerdeConverter<Object, ByteBuffer, C> {

        private final TestSerdeConverter<Object, ByteBuffer, C> delegate;
        private final Class<C> contextClass;

        @Override
        public Class<Object> getInputClass() {
            return Object.class;
        }

        @Override
        public Class<ByteBuffer> getOutputClass() {
            return ByteBuffer.class;
        }

        @Override
        public ByteBuffer convert(Object input, C context) {
            if (input instanceof byte[] bytes) {
                return TestSerdeConverter.wrap(bytes);
            }
            if (input instanceof ByteBuffer buffer) {
                return buffer.duplicate();
            }
            return delegate.convert(input, context);
        }
    }
}
