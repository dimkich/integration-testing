package io.github.dimkich.integration.testing.s3;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.execution.StubBean;
import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3Properties;
import io.github.dimkich.integration.testing.s3.config.container.S3ContainerProperties;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * XML driven S3 integration tests against two MinIO containers.
 * <p>
 * {@link EnableTestS3} starts one container per connection declared in
 * {@code application-test.yml} and publishes their real endpoints. The primary {@code s3}
 * connection is used by the existing cases; {@code replica} demonstrates a second MinIO instance.
 */
@EnableTestS3
@ActiveProfiles("test")
@SpringBootTest(classes = {S3TestConfig.class, S3ReplicaTestConfig.class})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@StubBean(name = "s3S3Client", spy = true, methods = {"bucketExists", "listObjects", "removeObjects"})
public class S3Test {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @Autowired
    private S3Properties s3Properties;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("s3.xml");
    }

    @Test
    void readsConnectionsFromApplicationConfig() {
        assertThat(s3Properties.getConnections()).containsOnlyKeys("s3", "replica");

        S3ConnectionProperties primary = s3Properties.getConnection("s3");
        assertThat(primary.getContainer()).isNotNull();
        assertThat(primary.getContainer().isEnabled()).isTrue();
        assertThat(primary.getContainer().getDockerImage()).isNull();
        assertThat(primary.getContainer().getDefaultDockerImage()).isEqualTo(S3ContainerProperties.DEFAULT_IMAGE);
        assertThat(primary.getContainer().getDirectory()).isEqualTo("/tmp/minio-module-data");
        assertThat(primary.resolvePrefetch()).isTrue();
        assertThat(primary.getAccessKey()).isEqualTo("testAccessKey");
        assertThat(primary.getHost()).isNotBlank();
        assertThat(primary.getPort()).isPositive();
        assertThat(primary.getBuckets()).containsExactlyInAnyOrder(
                "test-bucket", "other-bucket", "empty-bucket");

        S3ConnectionProperties replica = s3Properties.getConnection("replica");
        assertThat(replica.getContainer()).isNotNull();
        assertThat(replica.getContainer().getDirectory()).isEqualTo("/tmp/minio-replica-data");
        assertThat(replica.resolvePrefetch()).isTrue();
        assertThat(replica.getAccessKey()).isEqualTo("replicaAccessKey");
        assertThat(replica.getHost()).isNotBlank();
        assertThat(replica.getPort()).isPositive();
    }
}
