package io.github.dimkich.integration.testing.s3.config.container;

import io.github.dimkich.integration.testing.container.AbstractNamedContainerProvider;
import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionBaseProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3Properties;
import io.github.dimkich.integration.testing.s3.storage.S3BucketCreator;
import io.minio.MinioClient;
import org.springframework.util.StringUtils;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * S3 adapter of the named container bootstrap.
 * <p>
 * The core {@link AbstractNamedContainerProvider} creates and starts the container. This provider
 * applies the selected preset: image defaults, port, environment, command and readiness check.
 * Every preset is started through the same generic container path; MinIO keeps its command built
 * from the configured data directory, and a generic container requires an explicit image.
 */
class S3ContainerProvider extends AbstractNamedContainerProvider<S3ConnectionBaseProperties, S3ContainerProperties> {

    S3ContainerProvider() {
        super("S3", S3Properties.CONNECTIONS_PREFIX, S3ConnectionBaseProperties.class,
                S3ConnectionBaseProperties::new);
    }

    @Override
    public boolean isContainerized(S3ConnectionBaseProperties connection) {
        return connection.isContainerized();
    }

    @Override
    public Set<String> getSpecificationProperties() {
        return Set.of("container", "host", "access-key", "secret-key", "region", "buckets");
    }

    @Override
    protected S3ContainerProperties getContainerProperties(S3ConnectionBaseProperties connection) {
        return connection.getContainer() == null ? new S3ContainerProperties() : connection.getContainer();
    }

    @Override
    protected GenericContainer<?> createContainer(S3ContainerProperties properties) {
        if (properties.resolveType().requiresImage()
                && !StringUtils.hasText(properties.getDockerImage())) {
            throw new IllegalStateException(
                    "S3 container type 'generic' requires the container.docker-image property");
        }
        return super.createContainer(properties);
    }

    @Override
    protected void configureContainer(GenericContainer<?> container, S3ConnectionBaseProperties connection,
                                      S3ContainerProperties properties) {
        int port = properties.resolvePort();
        container.withExposedPorts(port);
        properties.resolvePresetEnv().forEach(container::withEnv);
        applyCredentialEnv(container, connection, properties);
        applyCommand(container, properties);
        applyWait(container, properties, port);
    }

    @Override
    protected Map<String, Object> endpointProperties(String name, S3ConnectionBaseProperties connection,
                                                     GenericContainer<?> container) {
        int port = getContainerProperties(connection).resolvePort();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("host", container.getHost());
        values.put("port", container.getMappedPort(port));
        values.put("access-key", connection.resolveAccessKey());
        values.put("secret-key", connection.resolveSecretKey());
        values.put("region", connection.resolveRegion());
        values.put("secure", false);
        values.put("container.enabled", true);
        return values;
    }

    @Override
    protected void afterStart(String name, S3ConnectionBaseProperties connection,
                              S3ContainerProperties properties, GenericContainer<?> container) {
        MinioClient client = connection.createClient(container.getHost(),
                container.getMappedPort(properties.resolvePort()));
        new S3BucketCreator(name, client).ensure(connection.getBuckets());
    }

    @Override
    public void initializeExternal(String name, S3ConnectionBaseProperties connection) {
        connection.validateExternal(name);
        new S3BucketCreator(name, connection.createClient()).ensure(connection.getBuckets());
    }

    private void applyCredentialEnv(GenericContainer<?> container, S3ConnectionBaseProperties connection,
                                    S3ContainerProperties properties) {
        putEnv(container, properties.resolveAccessKeyEnv(), connection.resolveAccessKey());
        putEnv(container, properties.resolveSecretKeyEnv(), connection.resolveSecretKey());
        putEnv(container, properties.resolveRegionEnv(), connection.resolveRegion());
    }

    private void applyCommand(GenericContainer<?> container, S3ContainerProperties properties) {
        List<String> command = properties.resolveCommand();
        if (!command.isEmpty()) {
            container.withCommand(command.toArray(String[]::new));
        }
    }

    private void applyWait(GenericContainer<?> container, S3ContainerProperties properties, int port) {
        if (StringUtils.hasText(properties.getWaitLogMessage())
                && StringUtils.hasText(properties.getWaitHttpPath())) {
            throw new IllegalStateException(
                    "S3 container cannot use both wait-log-message and wait-http-path");
        }
        String logMessage = properties.resolveWaitLogMessage();
        if (StringUtils.hasText(logMessage)) {
            container.waitingFor(Wait.forLogMessage(logMessage, properties.resolveWaitLogTimes()));
            return;
        }
        String httpPath = properties.resolveWaitHttpPath();
        if (StringUtils.hasText(httpPath)) {
            container.waitingFor(Wait.forHttp(httpPath).forPort(port)
                    .forStatusCode(properties.resolveWaitHttpStatus()));
        }
    }

    private void putEnv(GenericContainer<?> container, String name, String value) {
        if (StringUtils.hasText(name)) {
            container.withEnv(name, value);
        }
    }
}
