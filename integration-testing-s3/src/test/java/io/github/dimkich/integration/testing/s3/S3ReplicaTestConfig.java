package io.github.dimkich.integration.testing.s3;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Test application configuration for the replica S3 connection: a second client that plays the
 * role of an application working with another MinIO instance.
 */
@Configuration
public class S3ReplicaTestConfig {

    @Bean
    public MinioClient sutReplicaS3Client(
            @Value("${integration.testing.s3.connections.replica.host}") String host,
            @Value("${integration.testing.s3.connections.replica.port}") int port,
            @Value("${integration.testing.s3.connections.replica.access-key}") String accessKey,
            @Value("${integration.testing.s3.connections.replica.secret-key}") String secretKey,
            @Value("${integration.testing.s3.connections.replica.region:us-east-1}") String region) {
        return MinioClient.builder()
                .endpoint(host, port, false)
                .credentials(accessKey, secretKey)
                .region(region)
                .build();
    }

    @Bean
    public S3TestFacade replicaTestFacade(MinioClient sutReplicaS3Client) {
        return new S3TestFacade(sutReplicaS3Client);
    }
}
