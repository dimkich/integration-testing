package io.github.dimkich.integration.testing.s3;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.execution.StubBean;
import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3Properties;
import io.github.dimkich.integration.testing.s3.config.container.S3ContainerProperties;
import io.github.dimkich.integration.testing.s3.config.container.S3ContainerType;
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
 * XML driven S3 integration tests in auto-discovery mode: the only connection {@code localstack}
 * has no configured buckets, so the module discovers every bucket visible to the credentials on
 * its started LocalStack instance. The connection uses the LocalStack container preset; prefetch
 * is deliberately enabled in the YAML to verify that a non-MinIO preset ignores it and keeps the
 * regular listing path.
 */
@EnableTestS3
@ActiveProfiles("scan")
@SpringBootTest(classes = S3ScanTestConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@StubBean(name = "localstackS3Client", spy = true, methods = {"removeBucket"})
public class S3ScanTest {

    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @Autowired
    private S3Properties s3Properties;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("s3-scan.xml");
    }

    @Test
    void usesLocalStackContainerInScanMode() {
        assertThat(s3Properties.getConnections()).containsOnlyKeys("localstack");

        S3ConnectionProperties connection = s3Properties.getConnection("localstack");
        assertThat(connection.isScanMode()).isTrue();
        assertThat(connection.getBuckets()).isEmpty();
        assertThat(connection.resolvePrefetch()).isFalse();

        S3ContainerProperties container = connection.getContainer();
        assertThat(container).isNotNull();
        assertThat(container.isEnabled()).isTrue();
        assertThat(container.getType()).isEqualTo(S3ContainerType.LOCALSTACK);
        assertThat(container.getDockerImage()).isNull();
        assertThat(container.getDefaultDockerImage()).isEqualTo("localstack/localstack:3.8.1");
        assertThat(container.resolvePort()).isEqualTo(4566);
        assertThat(container.resolveWaitLogMessage()).isNotBlank();
        assertThat(connection.getHost()).isNotBlank();
        assertThat(connection.getPort()).isPositive();
    }
}
