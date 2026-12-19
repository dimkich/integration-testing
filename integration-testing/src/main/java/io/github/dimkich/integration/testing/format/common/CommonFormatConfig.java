package io.github.dimkich.integration.testing.format.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.dimkich.integration.testing.*;
import io.github.dimkich.integration.testing.config.SimpleTypeDetector;
import io.github.dimkich.integration.testing.execution.CallRealMethod;
import io.github.dimkich.integration.testing.format.common.location.StoreLocationModule;
import io.github.dimkich.integration.testing.format.common.map.LinkedHashMapObjectObject;
import io.github.dimkich.integration.testing.format.common.map.LinkedHashMapStringObject;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringObject;
import io.github.dimkich.integration.testing.format.common.map.LinkedMultiValueMapStringString;
import io.github.dimkich.integration.testing.format.common.map.MapAsEntriesModule;
import io.github.dimkich.integration.testing.format.common.mixin.*;
import io.github.dimkich.integration.testing.format.common.serializer.BigDecimalSerializer;
import io.github.dimkich.integration.testing.format.common.serializer.ExceptionMessageSerializer;
import io.github.dimkich.integration.testing.format.common.serializer.InetAddressDeserializer;
import io.github.dimkich.integration.testing.format.common.serializer.InetAddressSerializer;
import io.github.dimkich.integration.testing.format.common.serializer.IteratorDeserializer;
import io.github.dimkich.integration.testing.format.common.type.TypeGenerator;
import io.github.dimkich.integration.testing.format.common.type.TypeParser;
import io.github.dimkich.integration.testing.format.common.type.TypeResolverFactory;
import io.github.dimkich.integration.testing.message.ExceptionDto;
import io.github.dimkich.integration.testing.message.ExceptionMessageNormalizer;
import io.github.dimkich.integration.testing.storage.diff.model.DiffResult;
import io.github.sugarcubes.cloner.CopyAction;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.validation.FieldError;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;

@Configuration
@ConditionalOnClass(ObjectMapper.class)
@Import({ObjectMapperConfigurer.class, TypeResolverFactory.class, TypeParser.class, TypeGenerator.class,
        SimpleTypeDetector.class, ExceptionMessageSerializer.class})
public class CommonFormatConfig {
    @Bean
    TestSetupModule commonFormatTestSetupModule(ConfigurableListableBeanFactory beanFactory) throws ClassNotFoundException {
        return new TestSetupModule()
                .setHandlerInstantiator(new FormatHandlerInstantiator(beanFactory))
                .addParentType(Object.class).addParentType(Throwable.class).addParentType(Test.class)
                .addParentType(Type.class)
                .addBaseType(ParameterizedTypeReference.class).addBaseType(Type.class)
                .addBaseType(InetAddress.class)
                .addSubTypes(TestContainer.class, "Container")
                .addSubTypes(TestCase.class, "Case")
                .addSubTypes(TestPart.class, "Part")
                .addSubTypes(DiffResult.class)
                .addSubTypes(byte[].class, "byte[]")
                .addSubTypes(short[].class, "short[]")
                .addSubTypes(int[].class, "int[]")
                .addSubTypes(long[].class, "long[]")
                .addSubTypes(double[].class, "double[]")
                .addSubTypes(boolean[].class, "boolean[]")
                .addSubTypes(char[].class, "char[]")
                .addSubTypes(Object[].class, "Object[]")
                .addSubTypes(String[].class, "String[]")
                .addSubTypes(UUID.class, "UUID")
                .addAlias(ByteArrayResource.class, "Resource")
                .addAlias(Class.forName("java.util.ImmutableCollections$List12"), "ArrayList")
                .addAlias(Class.forName("java.util.ImmutableCollections$ListN"), "ArrayList")
                .addAlias(Class.forName("java.util.Collections$SingletonList"), "ArrayList")
                .addAlias(Class.forName("java.util.Arrays$ArrayList"), "ArrayList")
                .addAlias(Class.forName("java.util.Collections$UnmodifiableMap"), "LinkedHashMap")
                .addAlias(Class.forName("java.time.ZoneRegion"), "ZoneId")
                .addAlias(ZoneOffset.class, "ZoneId")
                .addSubTypes(String.class, Character.class, Long.class, Integer.class, Short.class, Byte.class,
                        Double.class, Float.class, BigDecimal.class, BigInteger.class, Boolean.class, ArrayList.class,
                        LinkedHashMap.class, TreeMap.class, LinkedHashSet.class, TreeSet.class, Class.class, Date.class,
                        LocalTime.class, OffsetTime.class, LocalDate.class, LocalDateTime.class,
                        ZonedDateTime.class, Instant.class, ZoneId.class,
                        boolean.class, char.class, byte.class, short.class, int.class, long.class, double.class,
                        float.class, SecureRandom.class, Resource.class, ByteArrayInputStream.class,
                        LinkedHashMapObjectObject.class, LinkedHashMapStringObject.class,
                        LinkedMultiValueMapStringString.class, LinkedMultiValueMapStringObject.class,
                        RuntimeException.class, CallRealMethod.class,
                        UnsupportedOperationException.class, IllegalStateException.class, NullPointerException.class,
                        IllegalArgumentException.class, NumberFormatException.class, ClassCastException.class,
                        AbstractMap.SimpleEntry.class, Duration.class)
                .clonerTypeAction(Throwable.class::isAssignableFrom, CopyAction.ORIGINAL)
                .clonerTypeAction(SecureRandom.class, CopyAction.ORIGINAL)
                .clonerTypeAction(ByteArrayInputStream.class, CopyAction.ORIGINAL)
                .clonerTypeAction(Resource.class::isAssignableFrom, CopyAction.ORIGINAL)
                .clonerTypeAction(Type.class::isAssignableFrom, CopyAction.ORIGINAL)
                .addPresetEqualsForType(SecureRandom.class, (sr1, sr2) -> true)
                .addPresetEqualsForType(ByteArrayInputStream.class, (o1, o2) -> {
                    byte[] b1 = o1.readAllBytes();
                    o1.reset();
                    byte[] b2 = o2.readAllBytes();
                    o2.reset();
                    return Arrays.equals(b1, b2);
                })
                .addJacksonModule(new SimpleModule().addSerializer(BigDecimal.class, new BigDecimalSerializer())
                        .addSerializer(InetAddress.class, new InetAddressSerializer())
                        .addDeserializer(Iterator.class, new IteratorDeserializer())
                        .addDeserializer(InetAddress.class, new InetAddressDeserializer())
                        .setMixInAnnotation(Throwable.class, ThrowableMixIn.class)
                        .setMixInAnnotation(ExceptionDto.class, ExceptionDtoMixIn.class)
                        .setMixInAnnotation(FieldError.class, FieldErrorMixIn.class)
                        .setMixInAnnotation(SecureRandom.class, SecureRandomMixIn.class)
                        .setMixInAnnotation(Resource.class, SpringResourceMixIn.class)
                        .setMixInAnnotation(ByteArrayInputStream.class, ByteArrayInputStreamMixIn.class)
                        .setMixInAnnotation(Type.class, TypeMixin.class)
                        .setMixInAnnotation(ParameterizedTypeReference.class, ParameterizedTypeReferenceMixIn.class))
                .addJacksonModule(new JavaTimeModule())
                .addJacksonModule(new StoreLocationModule())
                .addJacksonModule(new MapAsEntriesModule())
                .addJacksonModule(new ThrowableCauseModule());
    }

    /**
     * Composes exception message normalizers registered by all test setup modules.
     *
     * @param modules test setup modules of the current context
     * @return composed normalizer, identity when no rules are registered
     */
    @Bean
    ExceptionMessageNormalizer exceptionMessageNormalizer(List<TestSetupModule> modules) {
        return modules.stream()
                .flatMap(module -> module.getExceptionMessageNormalizers().stream())
                .reduce(ExceptionMessageNormalizer.identity(), ExceptionMessageNormalizer::andThen);
    }
}
