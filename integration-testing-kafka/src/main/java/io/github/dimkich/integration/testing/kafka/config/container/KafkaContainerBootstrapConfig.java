package io.github.dimkich.integration.testing.kafka.config.container;

import io.github.dimkich.integration.testing.container.NamedContainerRegistrar;
import io.github.dimkich.integration.testing.kafka.EnableTestKafka;
import io.github.dimkich.integration.testing.kafka.config.KafkaConnectionBaseProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the Kafka named container provider in the Spring Cloud bootstrap phase.
 * <p>
 * The core {@link NamedContainerRegistrar} discovers connections, binds their settings and
 * registers one {@code GenericContainer} bean per containerized connection. The Kafka-specific
 * startup and broker address publication live in {@link KafkaContainerProvider}.
 * <p>
 * Containers are registered only when the test class is annotated with {@link EnableTestKafka}.
 * A configured {@code bootstrap-servers} points the connection to an external broker, while a
 * {@code container} block overrides the settings or disables the container with
 * {@code enabled=false}.
 */
@Configuration
public class KafkaContainerBootstrapConfig {

    /**
     * Registers the Kafka connection registrar as a static bean so the configuration class itself
     * is not instantiated early as a {@code BeanDefinitionRegistryPostProcessor}.
     *
     * @return connection registrar
     */
    @Bean
    public static NamedContainerRegistrar<KafkaConnectionBaseProperties> kafkaContainerRegistrar() {
        return new NamedContainerRegistrar<>(new KafkaContainerProvider(), EnableTestKafka.class);
    }
}
