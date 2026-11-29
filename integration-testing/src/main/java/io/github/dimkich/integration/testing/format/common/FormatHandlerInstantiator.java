package io.github.dimkich.integration.testing.format.common;

import com.fasterxml.jackson.annotation.ObjectIdGenerator;
import com.fasterxml.jackson.annotation.ObjectIdResolver;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.cfg.HandlerInstantiator;
import com.fasterxml.jackson.databind.cfg.MapperConfig;
import com.fasterxml.jackson.databind.deser.ValueInstantiator;
import com.fasterxml.jackson.databind.introspect.Annotated;
import com.fasterxml.jackson.databind.jsontype.TypeIdResolver;
import com.fasterxml.jackson.databind.jsontype.TypeResolverBuilder;
import com.fasterxml.jackson.databind.ser.VirtualBeanPropertyWriter;
import com.fasterxml.jackson.databind.util.Converter;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;

/**
 * Jackson {@link HandlerInstantiator} that creates serializers, deserializers and
 * other handlers as Spring beans, so handlers can use dependency injection.
 */
public class FormatHandlerInstantiator extends HandlerInstantiator {
    private final AutowireCapableBeanFactory beanFactory;

    /**
     * Creates the instantiator.
     *
     * @param beanFactory the bean factory used to create handlers
     */
    public FormatHandlerInstantiator(AutowireCapableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    @Override
    public JsonSerializer<?> serializerInstance(SerializationConfig config,
                                                Annotated annotated, Class<?> implClass) {
        return (JsonSerializer<?>) resolve(implClass);
    }

    @Override
    public JsonDeserializer<?> deserializerInstance(DeserializationConfig config,
                                                    Annotated annotated, Class<?> implClass) {
        return (JsonDeserializer<?>) resolve(implClass);
    }

    @Override
    public KeyDeserializer keyDeserializerInstance(DeserializationConfig config,
                                                   Annotated annotated, Class<?> implClass) {
        return (KeyDeserializer) resolve(implClass);
    }

    @Override
    public TypeResolverBuilder<?> typeResolverBuilderInstance(MapperConfig<?> config,
                                                              Annotated annotated, Class<?> implClass) {
        return (TypeResolverBuilder<?>) resolve(implClass);
    }

    @Override
    public TypeIdResolver typeIdResolverInstance(MapperConfig<?> config,
                                                 Annotated annotated, Class<?> implClass) {
        return (TypeIdResolver) resolve(implClass);
    }

    @Override
    public ValueInstantiator valueInstantiatorInstance(MapperConfig<?> config,
                                                       Annotated annotated, Class<?> implClass) {
        return (ValueInstantiator) resolve(implClass);
    }

    @Override
    public ObjectIdGenerator<?> objectIdGeneratorInstance(MapperConfig<?> config,
                                                          Annotated annotated, Class<?> implClass) {
        return (ObjectIdGenerator<?>) resolve(implClass);
    }

    @Override
    public ObjectIdResolver resolverIdGeneratorInstance(MapperConfig<?> config,
                                                        Annotated annotated, Class<?> implClass) {
        return (ObjectIdResolver) resolve(implClass);
    }

    @Override
    public PropertyNamingStrategy namingStrategyInstance(MapperConfig<?> config,
                                                         Annotated annotated, Class<?> implClass) {
        return (PropertyNamingStrategy) resolve(implClass);
    }

    @Override
    public Converter<?, ?> converterInstance(MapperConfig<?> config,
                                             Annotated annotated, Class<?> implClass) {
        return (Converter<?, ?>) resolve(implClass);
    }

    @Override
    public VirtualBeanPropertyWriter virtualPropertyWriterInstance(MapperConfig<?> config,
                                                                   Class<?> implClass) {
        return (VirtualBeanPropertyWriter) resolve(implClass);
    }

    /**
     * Uses a bean declared in the context when there is one, otherwise creates a handler and lets
     * Spring inject its dependencies.
     */
    private <T> T resolve(Class<T> implClass) {
        return beanFactory.getBeanProvider(implClass).getIfAvailable(() -> beanFactory.createBean(implClass));
    }
}
