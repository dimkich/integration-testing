package io.github.dimkich.integration.testing.serde.provider;

import java.nio.ByteBuffer;

import io.github.dimkich.integration.testing.serde.ComponentRole;
import io.github.dimkich.integration.testing.serde.TestSerdeContext;
import io.github.dimkich.integration.testing.serde.TestSerdeConverter;
import io.github.dimkich.integration.testing.serde.TestSerdeProviderFactory;
import io.github.dimkich.integration.testing.serde.platform.TestRecordProperties;
import lombok.Getter;
import org.springframework.lang.Nullable;

@Getter
@SuppressWarnings("deprecation")
public class RecordOnlySerializerProvider
        implements TestSerdeProviderFactory<Object, ByteBuffer, TestSerdeContext, ComponentRole,
        TestRecordProperties> {

    private final Class<Object> inputClass = Object.class;
    private final Class<ByteBuffer> outputClass = ByteBuffer.class;
    private final Class<TestSerdeContext> contextClass = TestSerdeContext.class;
    private final Class<TestRecordProperties> propertiesClass = TestRecordProperties.class;
    private final String name = "record-only";

    @Override
    public TestSerdeConverter<Object, ByteBuffer, TestSerdeContext> create(TestRecordProperties config,
                                                                       Class<Object> inputClass,
                                                                       Class<ByteBuffer> outputClass,
                                                                       Class<TestSerdeContext> contextClass,
                                                                       @Nullable ComponentRole role) {
        return new TaggedSerializer("ONLY");
    }
}
