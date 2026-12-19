package io.github.dimkich.integration.testing.format.common;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.deser.BeanDeserializerModifier;
import com.fasterxml.jackson.databind.deser.std.DelegatingDeserializer;
import com.fasterxml.jackson.databind.deser.std.ThrowableDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import io.github.dimkich.integration.testing.format.common.serializer.ThrowableCauseDeserializer;

import java.lang.reflect.Constructor;

public class ThrowableCauseModule extends SimpleModule {
    public ThrowableCauseModule() {
        super();
        setDeserializerModifier(new BeanDeserializerModifier() {
            @Override
            public JsonDeserializer<?> modifyDeserializer(DeserializationConfig config, BeanDescription beanDesc,
                                                          JsonDeserializer<?> deserializer) {
                Class<?> beanClass = beanDesc.getBeanClass();
                if (isThrowableDeserializer(deserializer)
                        && Throwable.class.isAssignableFrom(beanClass)
                        && hasCauseOnlyConstructor(beanClass)) {
                    return new ThrowableCauseDeserializer(beanClass.asSubclass(Throwable.class));
                }
                return deserializer;
            }
        });
    }

    private static boolean isThrowableDeserializer(JsonDeserializer<?> deserializer) {
        JsonDeserializer<?> current = deserializer;
        while (current instanceof DelegatingDeserializer delegating) {
            current = delegating.getDelegatee();
        }
        return current instanceof ThrowableDeserializer;
    }

    private static boolean hasCauseOnlyConstructor(Class<?> beanClass) {
        boolean hasCauseConstructor = false;
        for (Constructor<?> constructor : beanClass.getDeclaredConstructors()) {
            if (constructor.isAnnotationPresent(JsonCreator.class)) {
                return false;
            }
            Class<?>[] parameterTypes = constructor.getParameterTypes();
            if (parameterTypes.length == 0) {
                return false;
            }
            if (parameterTypes.length == 1 && parameterTypes[0] == String.class) {
                return false;
            }
            if (parameterTypes.length == 1 && parameterTypes[0] == Throwable.class) {
                hasCauseConstructor = true;
            }
        }
        return hasCauseConstructor;
    }
}
