package io.github.dimkich.integration.testing.serde.providers;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.function.Supplier;

/**
 * Lazily creates and caches the default mapper used when the context has no mapper bean.
 */
public final class LazyObjectMapper {
    private final Supplier<ObjectMapper> factory;

    private volatile ObjectMapper mapper;

    /**
     * Creates the holder.
     *
     * @param factory supplier of the default mapper
     */
    public LazyObjectMapper(Supplier<ObjectMapper> factory) {
        this.factory = factory;
    }

    /**
     * Returns the cached mapper, creating it on the first call.
     *
     * @return default mapper
     */
    public ObjectMapper get() {
        ObjectMapper current = mapper;
        if (current == null) {
            synchronized (this) {
                current = mapper;
                if (current == null) {
                    current = factory.get();
                    mapper = current;
                }
            }
        }
        return current;
    }
}
