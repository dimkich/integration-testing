package io.github.dimkich.integration.testing.s3;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.s3.custom.Base64ContentDeserializerProvider;
import io.github.dimkich.integration.testing.s3.custom.Base64ContentSerializerProvider;
import io.github.dimkich.integration.testing.s3.custom.PrefixSerdeCodec;
import io.github.dimkich.integration.testing.s3.storage.S3DataStorage;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import io.minio.BucketExistsArgs;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.RemoveObjectsArgs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Test application configuration: the primary S3 client that plays the role of the application
 * under test. The framework opens its own client for every connection declared under
 * {@code integration.testing.s3.connections}.
 * <p>
 * Two Jackson mappers are registered to verify the default and the explicit mapper selection:
 * the primary {@code snakeCaseObjectMapper} is used when an object does not name a mapper, and
 * {@code camelCaseObjectMapper} is selected by {@code object-mapper-ref}.
 * <p>
 * The custom serde beans demonstrate the user extension points: the provider pair is selected by
 * the provider name in YAML, and {@link PrefixSerdeCodec} is selected by {@code bean-ref}.
 */
@Configuration
public class S3TestConfig {

    @Bean
    public MinioClient s3S3Client(@Value("${integration.testing.s3.connections.s3.host}") String host,
                                   @Value("${integration.testing.s3.connections.s3.port}") int port,
                                   @Value("${integration.testing.s3.connections.s3.access-key}") String accessKey,
                                   @Value("${integration.testing.s3.connections.s3.secret-key}") String secretKey,
                                   @Value("${integration.testing.s3.connections.s3.region:us-east-1}") String region) {
        return MinioClient.builder()
                .endpoint(host, port, false)
                .credentials(accessKey, secretKey)
                .region(region)
                .build();
    }

    @Bean
    public S3TestFacade s3TestFacade(MinioClient s3S3Client) {
        return new S3TestFacade(s3S3Client);
    }

    @Bean
    public Base64ContentSerializerProvider base64ContentSerializerProvider() {
        return new Base64ContentSerializerProvider();
    }

    @Bean
    public Base64ContentDeserializerProvider base64ContentDeserializerProvider() {
        return new Base64ContentDeserializerProvider();
    }

    @Bean
    public PrefixSerdeCodec prefixSerdeCodec() {
        return new PrefixSerdeCodec();
    }

    /**
     * Exposes the framework storage so an XML case can verify recovery after a failed S3
     * operation.
     *
     * @param storages   framework storages of the test context
     * @param s3S3Client client of the primary connection
     * @return storage probe
     */
    @Bean
    public S3StorageProbe s3StorageProbe(TestDataStorages storages, MinioClient s3S3Client) {
        return new S3StorageProbe(storages.getTestDataStorage("s3", S3DataStorage.class), s3S3Client);
    }

    @Bean
    public TestSetupModule s3TestTypesModule() {
        return new TestSetupModule()
                .addSubTypes(TypedOrder.class, BucketExistsArgs.class, ListObjectsArgs.class,
                        RemoveObjectsArgs.class,
                        S3TestErrors.ServerUnavailableException.class,
                        S3TestErrors.MinioNotInitializedException.class,
                        S3TestErrors.ServerNotInitializedException.class,
                        S3TestErrors.NoSuchBucketException.class)
                .addEqualsForType(BucketExistsArgs.class, (left, right) -> true)
                .addEqualsForType(ListObjectsArgs.class, (left, right) -> true)
                .addEqualsForType(RemoveObjectsArgs.class, (left, right) -> true);
    }

    @Bean
    @Primary
    public ObjectMapper snakeCaseObjectMapper() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        return objectMapper;
    }

    @Bean
    public ObjectMapper camelCaseObjectMapper() {
        return new ObjectMapper();
    }
}
