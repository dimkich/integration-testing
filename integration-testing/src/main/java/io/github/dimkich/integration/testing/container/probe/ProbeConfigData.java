package io.github.dimkich.integration.testing.container.probe;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.springframework.boot.context.config.ConfigData;
import org.springframework.boot.context.config.ConfigDataLoader;
import org.springframework.boot.context.config.ConfigDataLoaderContext;
import org.springframework.boot.context.config.ConfigDataLocation;
import org.springframework.boot.context.config.ConfigDataLocationResolver;
import org.springframework.boot.context.config.ConfigDataLocationResolverContext;
import org.springframework.boot.context.config.ConfigDataResource;
import org.springframework.core.Ordered;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Config data gate active only during the pre-Spring probe.
 * <p>
 * The class is both the resolver and the loader of remote locations. Spring Boot instantiates it
 * through {@link ConfigDataLocationResolver} and {@link ConfigDataLoader} registrations, so it
 * reports a remote location as loaded with empty data. Local locations are left to Spring Boot,
 * and the real application context resolves its config data exactly as before.
 * <p>
 * The gate is a thread-local flag, so the real application context is not affected.
 */
public final class ProbeConfigData
        implements ConfigDataLocationResolver<ProbeConfigData.SkippedResource>,
        ConfigDataLoader<ProbeConfigData.SkippedResource>, Ordered {

    private static final Set<String> LOCAL_SCHEMES = Set.of(
            "classpath", "classpath*", "file", "jar", "configtree");

    @Override
    public boolean isResolvable(ConfigDataLocationResolverContext context,
                                ConfigDataLocation location) {
        return ProbeContext.skipped() != null && !isLocal(location.getValue());
    }

    @Override
    public List<SkippedResource> resolve(ConfigDataLocationResolverContext context,
                                         ConfigDataLocation location) {
        return List.of(new SkippedResource(location));
    }

    @Override
    public ConfigData load(ConfigDataLoaderContext context, SkippedResource resource) {
        ProbeContext.locationSkipped(resource.getLocation().toString());
        return ConfigData.EMPTY;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    /**
     * Returns whether the location can be resolved without a remote config source.
     *
     * @param value location value without the {@code optional:} prefix
     * @return {@code true} for a local location
     */
    private static boolean isLocal(String value) {
        if (value == null || value.isEmpty()) {
            return true;
        }
        int colon = value.indexOf(':');
        if (colon < 0) {
            return true;
        }
        String scheme = value.substring(0, colon);
        if (scheme.length() == 1 && Character.isLetter(scheme.charAt(0))) {
            // Windows drive letter, for example C:/config/application.yml.
            return true;
        }
        return LOCAL_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT));
    }

    /**
     * Config data resource of a remote location skipped by the probe.
     * <p>
     * The resource exists only to report the location as loaded. The loader returns empty config
     * data and never touches the remote source.
     */
    @Getter
    @EqualsAndHashCode(callSuper = false)
    public static final class SkippedResource extends ConfigDataResource {

        private final ConfigDataLocation location;

        private SkippedResource(ConfigDataLocation location) {
            super(location.isOptional());
            this.location = location;
        }

        @Override
        public String toString() {
            return "probe-skipped:" + location;
        }
    }
}
