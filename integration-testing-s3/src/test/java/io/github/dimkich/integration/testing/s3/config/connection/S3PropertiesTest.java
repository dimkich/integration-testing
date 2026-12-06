package io.github.dimkich.integration.testing.s3.config.connection;

import io.github.dimkich.integration.testing.config.PropertyInheritanceMerger;
import io.github.dimkich.integration.testing.s3.config.container.S3ContainerProperties;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import io.github.sugarcubes.cloner.Cloner;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of the S3 configuration normalization, inheritance and validation.
 */
class S3PropertiesTest {

    private static final Cloner IDENTITY_CLONER = new Cloner() {
        @Override
        public <T> T clone(T object) {
            return object;
        }
    };

    private final PropertyInheritanceMerger merger = new PropertyInheritanceMerger(IDENTITY_CLONER);

    @Test
    void initSetsDefaultsForNullSections() {
        S3Properties properties = new S3Properties();
        properties.setMerger(merger);
        properties.setContent(null);
        properties.setKeys(null);
        properties.setExcludedFields(null);
        properties.setConnections(null);

        properties.init();

        assertThat(properties.getContent()).isNotNull();
        assertThat(properties.getKeys()).isEmpty();
        assertThat(properties.getExcludedFields()).isEmpty();
        assertThat(properties.getConnections()).isEmpty();
    }

    @Test
    void initFillsNullConnectionSettings() {
        S3ConnectionProperties connection = connectionWithContainer();
        connection.setBuckets(null);
        connection.setExcludedFields(null);
        connection.setKeys(null);
        connection.setContent(null);

        S3Properties properties = properties("s3", connection);
        properties.init();

        assertThat(connection.getBuckets()).isEmpty();
        assertThat(connection.getExcludedFields()).isEmpty();
        assertThat(connection.getKeys()).isEmpty();
        assertThat(connection.getContent()).isNotNull();
        assertThat(connection.getContainer().isEnabled()).isTrue();
    }

    @Test
    void initRejectsNullConnection() {
        Map<String, S3ConnectionProperties> connections = new LinkedHashMap<>();
        connections.put("s3", null);
        S3Properties properties = new S3Properties();
        properties.setMerger(merger);
        properties.setConnections(connections);

        assertThatThrownBy(properties::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must not be empty");
    }

    @Test
    void initMergesGlobalDefaultsIntoConnection() {
        StandardSerdeProperties globalContent = new StandardSerdeProperties();
        globalContent.setType("json");
        S3KeyProperties globalKey = new S3KeyProperties();
        globalKey.setType("xml");

        S3Properties properties = new S3Properties();
        properties.setMerger(merger);
        properties.setContent(globalContent);
        properties.setKeys(new LinkedHashMap<>(Map.of("in/", globalKey)));
        properties.setExcludedFields(new LinkedHashSet<>(Set.of("customer.name")));
        S3ConnectionProperties connection = connectionWithContainer();
        properties.setConnections(new LinkedHashMap<>(Map.of("s3", connection)));

        properties.init();

        assertThat(connection.getContent().getType()).isEqualTo("json");
        assertThat(connection.getKeys()).containsKey("in/");
        assertThat(connection.getKeys().get("in/").getType()).isEqualTo("xml");
        assertThat(connection.getKeys().get("in/").getExcludedFields()).contains("customer.name");
        assertThat(connection.getExcludedFields()).contains("customer.name");
    }

    @Test
    void connectionOverridesGlobalContent() {
        StandardSerdeProperties globalContent = new StandardSerdeProperties();
        globalContent.setType("json");
        StandardSerdeProperties connectionContent = new StandardSerdeProperties();
        connectionContent.setType("string");

        S3Properties properties = new S3Properties();
        properties.setMerger(merger);
        properties.setContent(globalContent);
        S3ConnectionProperties connection = connectionWithContainer();
        connection.setContent(connectionContent);
        properties.setConnections(new LinkedHashMap<>(Map.of("s3", connection)));

        properties.init();

        assertThat(connection.getContent().getType()).isEqualTo("string");
    }

    @Test
    void initRejectsBlankKeyPattern() {
        S3ConnectionProperties connection = connectionWithContainer();
        S3KeyProperties key = new S3KeyProperties();
        key.setType("json");
        connection.setKeys(new LinkedHashMap<>(Map.of(" ", key)));

        S3Properties properties = properties("s3", connection);

        assertThatThrownBy(properties::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must not be blank");
    }

    @Test
    void initRejectsExternalConnectionWithoutHost() {
        S3ConnectionProperties connection = externalConnection();
        connection.setAccessKey("key");
        connection.setSecretKey("secret");

        S3Properties properties = properties("s3", connection);

        assertThatThrownBy(properties::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("has no host");
    }

    @Test
    void initRejectsExternalConnectionWithoutCredentials() {
        S3ConnectionProperties connection = externalConnection();
        connection.setHost("localhost");
        connection.setAccessKey("key");

        S3Properties properties = properties("s3", connection);

        assertThatThrownBy(properties::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("has no credentials");
    }

    @Test
    void initRejectsInvalidConnectionName() {
        S3Properties properties = properties("1bad", connectionWithContainer());

        assertThatThrownBy(properties::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must match");
    }

    @Test
    void getConnectionReturnsConfiguredConnectionAndRejectsUnknown() {
        S3ConnectionProperties connection = connectionWithContainer();
        S3Properties properties = properties("s3", connection);
        properties.init();

        assertThat(properties.getConnection("s3")).isSameAs(connection);
        assertThatThrownBy(() -> properties.getConnection("unknown"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("is not configured");
        assertThatThrownBy(() -> new S3Properties().getConnection("s3"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("is not configured");
    }

    @Test
    void initRejectsInvalidSerdeConfig() {
        S3KeyProperties key = new S3KeyProperties();
        key.setType("json");
        key.setBeanRef("testValueSerializer");
        S3ConnectionProperties connection = connectionWithContainer();
        connection.setKeys(new LinkedHashMap<>(Map.of("in/", key)));

        S3Properties properties = properties("s3", connection);

        assertThatThrownBy(properties::init)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid serde config");
    }

    private S3Properties properties(String name, S3ConnectionProperties connection) {
        S3Properties properties = new S3Properties();
        properties.setMerger(merger);
        properties.setConnections(new LinkedHashMap<>(Map.of(name, connection)));
        return properties;
    }

    private static S3ConnectionProperties connectionWithContainer() {
        S3ConnectionProperties connection = new S3ConnectionProperties();
        connection.setContainer(new S3ContainerProperties());
        return connection;
    }

    private static S3ConnectionProperties externalConnection() {
        S3ConnectionProperties connection = new S3ConnectionProperties();
        S3ContainerProperties container = new S3ContainerProperties();
        container.setEnabled(false);
        connection.setContainer(container);
        return connection;
    }
}
