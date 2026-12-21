package io.github.dimkich.integration.testing.format.common.polymorphic.unwrapped;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.module.SimpleModule;
import io.github.dimkich.integration.testing.execution.StubCall;
import io.github.dimkich.integration.testing.format.common.map.dto.MapEntryKeyAsAttribute;
import io.github.dimkich.integration.testing.initialization.bean.property.BeanPropertyInit;
import lombok.Data;

public class DisablePolymorphicUnwrappedModule extends SimpleModule {
    public DisablePolymorphicUnwrappedModule() {
        super();
        setMixInAnnotation(MapEntryKeyAsAttribute.class, MapEntryKeyAsAttributeMixIn.class);
        setMixInAnnotation(BeanPropertyInit.PropertyEntry.class, PropertyEntryMixIn.class);
        setMixInAnnotation(StubCall.ArgChange.class, ArgChangeMixIn.class);
    }

    @Data
    public static class MapEntryKeyAsAttributeMixIn {
        @JsonUnwrapped(enabled = false)
        private Object value;
    }

    @Data
    public static class PropertyEntryMixIn {
        @JsonUnwrapped(enabled = false)
        private Object value;
    }

    @Data
    public static class ArgChangeMixIn {
        @JsonUnwrapped(enabled = false)
        private Object value;
    }
}
