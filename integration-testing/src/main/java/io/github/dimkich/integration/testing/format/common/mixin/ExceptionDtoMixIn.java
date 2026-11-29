package io.github.dimkich.integration.testing.format.common.mixin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.github.dimkich.integration.testing.format.common.serializer.ExceptionMessageSerializer;

/**
 * Jackson mix-in that normalizes the message of {@link io.github.dimkich.integration.testing.message.ExceptionDto}
 * before it is written to expected data.
 */
public abstract class ExceptionDtoMixIn {
    /**
     * Returns the exception message.
     *
     * @return exception message
     */
    @JsonProperty
    @JsonSerialize(using = ExceptionMessageSerializer.class)
    public abstract String getMessage();
}
