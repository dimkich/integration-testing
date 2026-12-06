package io.github.dimkich.integration.testing.s3.config.connection;

import io.github.dimkich.integration.testing.s3.config.container.S3ContainerProperties;
import io.minio.MinioClient;
import lombok.Data;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Connection settings available before the application context is refreshed: endpoint, credentials,
 * container and buckets.
 * <p>
 * The serde settings ({@code content}, {@code keys} and {@code excluded-fields}) are bound later by
 * {@link S3ConnectionProperties}, when the core {@code String -> Type} converter is available.
 */
@Data
public class S3ConnectionBaseProperties {

    /** Default S3 API port. */
    public static final int DEFAULT_PORT = 9000;

    /** Default S3 region. */
    public static final String DEFAULT_REGION = "us-east-1";

    /** Default access key of an embedded container when the connection does not define one. */
    public static final String DEFAULT_ACCESS_KEY = "AKIAIOSFODNN7EXAMPLE";

    /** Default secret key of an embedded container when the connection does not define one. */
    public static final String DEFAULT_SECRET_KEY = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY";

    /** S3 host. */
    private String host;

    /** S3 API port. */
    private Integer port = DEFAULT_PORT;

    /** Access key used by the framework client. */
    private String accessKey;

    /** Secret key used by the framework client. */
    private String secretKey;

    /** Region sent by the client. Defaults to {@link #DEFAULT_REGION} to avoid a bucket location request. */
    private String region = DEFAULT_REGION;

    /** Whether the framework client uses TLS. */
    private Boolean secure = false;

    /** Container of this connection; {@code null} means the default MinIO preset. */
    private S3ContainerProperties container;

    /**
     * Enables best-effort background prefetch of changed object bodies. The recursive listing
     * stays authoritative, so lost notifications only skip the prefetch.
     * <p>
     * When not set, prefetch is enabled for an embedded MinIO container and disabled for every
     * other endpoint. An external MinIO endpoint enables it explicitly; a non-MinIO container
     * preset never supports prefetch.
     */
    private Boolean prefetch;

    /** Buckets managed by the connection; empty enables discovery of all visible buckets. */
    private Set<String> buckets = new LinkedHashSet<>();

    /**
     * Returns whether the connection uses an embedded container.
     * <p>
     * A {@code container} block decides on its own: it is active unless {@code enabled=false}.
     * Without the block, the connection is containerized unless an external {@code host} is
     * configured.
     *
     * @return {@code true} when the connection uses a container
     */
    public boolean isContainerized() {
        if (container != null) {
            return container.isEnabled();
        }
        return !StringUtils.hasText(getHost());
    }

    /**
     * Returns whether no buckets are configured and the connection has to discover them through
     * {@code ListBuckets}.
     *
     * @return {@code true} when the managed bucket set is discovered dynamically
     */
    public boolean isScanMode() {
        return buckets == null || buckets.isEmpty();
    }

    /**
     * Returns whether background object prefetch is effectively enabled.
     * <p>
     * An external endpoint has no way to describe its S3 implementation, so prefetch is opt-in
     * there. An embedded container is known: MinIO supports notifications, every other preset
     * does not, regardless of the setting. Without an explicit value, an embedded MinIO container
     * enables prefetch.
     *
     * @return {@code true} when prefetch should be used
     */
    public boolean resolvePrefetch() {
        if (false == isContainerized()) {
            return Boolean.TRUE.equals(prefetch);
        }
        if (null != container && false == container.resolveType().supportsNotifications()) {
            return false;
        }
        return null == prefetch || prefetch;
    }

    /**
     * Validates that an external connection has a host and credentials.
     *
     * @param name connection name used in error messages
     * @throws IllegalStateException when the host or credentials are missing
     */
    public void validateExternal(String name) {
        if (!StringUtils.hasText(host)) {
            throw new IllegalStateException("S3 connection '" + name + "' has no host: set "
                    + "integration.testing.s3.connections." + name + ".host or declare a container");
        }
        if (!StringUtils.hasText(accessKey) || !StringUtils.hasText(secretKey)) {
            throw new IllegalStateException("S3 connection '" + name + "' has no credentials: set "
                    + "integration.testing.s3.connections." + name + ".access-key and .secret-key");
        }
    }

    /**
     * Creates a client for an external or already published container connection.
     *
     * @return S3 client bound to the resolved connection settings
     */
    public MinioClient createClient() {
        return createClient(host, port == null ? DEFAULT_PORT : port);
    }

    /**
     * Creates a client for an explicit host and port, using the resolved credentials and region.
     * A container connection uses this method after the container has published its mapped host
     * and port.
     *
     * @param host S3 host
     * @param port S3 API port
     * @return S3 client bound to the resolved connection settings
     */
    public MinioClient createClient(String host, int port) {
        return MinioClient.builder()
                .endpoint(host, port, Boolean.TRUE.equals(secure))
                .credentials(resolveAccessKey(), resolveSecretKey())
                .region(resolveRegion())
                .build();
    }

    /**
     * Returns the access key of the embedded container: the configured value wins over the MinIO
     * default.
     *
     * @return resolved access key
     */
    public String resolveAccessKey() {
        return StringUtils.hasText(accessKey) ? accessKey : DEFAULT_ACCESS_KEY;
    }

    /**
     * Returns the secret key of the embedded container: the configured value wins over the MinIO
     * default.
     *
     * @return resolved secret key
     */
    public String resolveSecretKey() {
        return StringUtils.hasText(secretKey) ? secretKey : DEFAULT_SECRET_KEY;
    }

    /**
     * Returns the region sent by the client: the configured value wins over the default.
     *
     * @return resolved region
     */
    public String resolveRegion() {
        return StringUtils.hasText(region) ? region : DEFAULT_REGION;
    }
}
