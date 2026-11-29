package io.github.dimkich.integration.testing.format.common.serializer;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import io.github.dimkich.integration.testing.message.ExceptionMessageNormalizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Writes an exception message through the normalizers registered in
 * {@link io.github.dimkich.integration.testing.TestSetupModule}s.
 * <p>
 * Jackson creates serializers declared by mix-ins through
 * {@link io.github.dimkich.integration.testing.format.common.FormatHandlerInstantiator}, so the
 * normalizer is injected by Spring. A plain {@code ObjectMapper} without the framework
 * instantiator uses the no-arg construction path and leaves messages unchanged.
 */
@Component
public class ExceptionMessageSerializer extends JsonSerializer<String> {
    private ExceptionMessageNormalizer normalizer = ExceptionMessageNormalizer.identity();

    /**
     * Sets the normalizer used by this serializer.
     * <p>
     * The serializer is not a declared bean: {@code FormatHandlerInstantiator} creates it
     * through {@code AutowireCapableBeanFactory.createBean}, which processes this annotation.
     *
     * @param normalizer configured normalizer; when absent, messages are written unchanged
     */
    @Autowired(required = false)
    public void setNormalizer(
            @Qualifier("exceptionMessageNormalizer") ExceptionMessageNormalizer normalizer) {
        this.normalizer = normalizer;
    }

    @Override
    public void serialize(String value, JsonGenerator generator, SerializerProvider serializers) throws IOException {
        generator.writeString(normalizer.normalize(value));
    }
}
