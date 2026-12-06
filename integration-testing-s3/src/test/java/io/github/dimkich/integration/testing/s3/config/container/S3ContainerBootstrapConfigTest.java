package io.github.dimkich.integration.testing.s3.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerRegistrar;
import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionBaseProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests of the connection bootstrap: external endpoints, validation and container bean
 * registration.
 * <p>
 * Container startup is not tested here because it requires Docker; the integration tests cover it.
 */
class S3ContainerBootstrapConfigTest {

    private final NamedContainerRegistrar<S3ConnectionBaseProperties> registrar =
            new NamedContainerRegistrar<>(new S3ContainerProvider());

    @Test
    void doesNothingWithoutConnections() {
        DefaultListableBeanFactory registry = process(new MockEnvironment());

        assertThat(registry.getBeanDefinitionNames()).isEmpty();
    }

    @Test
    void usesExternalEndpointWhenContainerIsDisabled() {
        assertThatCode(() -> process(externalEnvironment("localhost")))
                .doesNotThrowAnyException();
    }

    @Test
    void doesNotRegisterExternalConnection() {
        DefaultListableBeanFactory registry = process(externalEnvironment("localhost"));

        assertThat(registry.getBeanDefinitionNames()).isEmpty();
    }

    @Test
    void registersContainerBeanPerConnection() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("integration.testing.s3.connections.s3.container.enabled", "true");
        environment.setProperty("integration.testing.s3.connections.replica.container.enabled", "true");

        DefaultListableBeanFactory registry = process(environment);

        assertThat(registry.getBeanDefinitionNames())
                .containsExactlyInAnyOrder("s3Container-s3", "s3Container-replica");
        assertThat(registry.getBeanDefinition("s3Container-s3").getDestroyMethodName()).isEqualTo("stop");
    }

    @Test
    void rejectsConnectionWithoutHost() {
        assertThatThrownBy(() -> process(externalEnvironment(null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("has no host");
    }

    @Test
    void rejectsConnectionWithoutCredentials() {
        MockEnvironment environment = externalEnvironment("localhost");
        environment.setProperty("integration.testing.s3.connections.ext.secret-key", "");

        assertThatThrownBy(() -> process(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("has no credentials");
    }

    @Test
    void rejectsInvalidConnectionName() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("integration.testing.s3.connections.1bad.container.enabled", "false");

        assertThatThrownBy(() -> process(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must match");
    }

    private DefaultListableBeanFactory process(MockEnvironment environment) {
        registrar.setEnvironment(environment);
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registrar.postProcessBeanDefinitionRegistry(registry);
        return registry;
    }

    private static MockEnvironment externalEnvironment(String host) {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("integration.testing.s3.connections.ext.container.enabled", "false");
        environment.setProperty("integration.testing.s3.connections.ext.access-key", "key");
        environment.setProperty("integration.testing.s3.connections.ext.secret-key", "secret");
        if (host != null) {
            environment.setProperty("integration.testing.s3.connections.ext.host", host);
        }
        return environment;
    }
}
