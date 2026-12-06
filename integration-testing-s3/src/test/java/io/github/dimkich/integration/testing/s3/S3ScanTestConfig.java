package io.github.dimkich.integration.testing.s3;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.s3.storage.S3DataStorage;
import io.github.dimkich.integration.testing.storage.TestDataStorages;
import io.minio.MinioClient;
import io.minio.RemoveBucketArgs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Test application configuration for the scan profile: the only connection {@code localstack}
 * has no buckets, so the module discovers them, and the container preset starts LocalStack. The
 * application client is built from the endpoint published by the bootstrap configuration.
 */
@Configuration
public class S3ScanTestConfig {

    @Bean
    public MinioClient sutLocalstackClient(
            @Value("${integration.testing.s3.connections.localstack.host}") String host,
            @Value("${integration.testing.s3.connections.localstack.port}") int port,
            @Value("${integration.testing.s3.connections.localstack.access-key}") String accessKey,
            @Value("${integration.testing.s3.connections.localstack.secret-key}") String secretKey,
            @Value("${integration.testing.s3.connections.localstack.region:us-east-1}") String region) {
        return MinioClient.builder()
                .endpoint(host, port, false)
                .credentials(accessKey, secretKey)
                .region(region)
                .build();
    }

    @Bean
    public S3TestFacade localstackTestFacade(MinioClient sutLocalstackClient) {
        return new S3TestFacade(sutLocalstackClient);
    }

    /**
     * Exposes the framework storage and client so an XML case can verify the seed retry after a
     * discovered bucket disappears between the listing and the upload.
     *
     * @param storages            framework storages of the test context
     * @param sutLocalstackClient client of the LocalStack connection
     * @return storage probe
     */
    @Bean
    public S3StorageProbe localstackStorageProbe(TestDataStorages storages, MinioClient sutLocalstackClient) {
        return new S3StorageProbe(storages.getTestDataStorage("localstack", S3DataStorage.class),
                sutLocalstackClient);
    }

    @Bean
    public TestSetupModule s3ScanTestTypesModule() {
        return new TestSetupModule()
                .addSubTypes(RemoveBucketArgs.class, S3TestErrors.NoSuchBucketException.class)
                .addEqualsForType(RemoveBucketArgs.class, (left, right) -> true);
    }
}
