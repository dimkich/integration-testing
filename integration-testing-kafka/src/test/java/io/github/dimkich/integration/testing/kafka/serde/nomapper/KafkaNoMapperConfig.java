package io.github.dimkich.integration.testing.kafka.serde.nomapper;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.kafka.OrderDto;
import io.github.dimkich.integration.testing.kafka.TestBean;
import io.github.dimkich.integration.testing.kafka.serde.ReceivedMessageStorage;
import io.github.dimkich.integration.testing.kafka.serde.text.TextSerDeConfig;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.core.KafkaAdmin;

import java.util.HashMap;
import java.util.Map;

/**
 * Kafka test configuration without {@code ObjectMapper} and {@code XmlMapper} beans: the
 * {@code spring-json} and {@code spring-xml} providers must fall back to their default mappers.
 */
@EnableKafka
@Configuration
@Import({ReceivedMessageStorage.class, TextSerDeConfig.class, NoMapperProcessor.class})
public class KafkaNoMapperConfig {

    @Value("${integration.testing.kafka.connections.kafka1.bootstrap-servers}")
    private String brokerList;

    @Bean
    public KafkaAdmin kafkaAdmin() {
        Map<String, Object> props = new HashMap<>();
        props.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, brokerList);
        return new KafkaAdmin(props);
    }

    @Bean
    public KafkaAdmin.NewTopics noMapperTopics() {
        return new KafkaAdmin.NewTopics(
                topic("json-spring-json-no-mapper-in"),
                topic("json-spring-json-no-mapper-out"),
                topic("xml-spring-xml-no-mapper-in"),
                topic("xml-spring-xml-no-mapper-out")
        );
    }

    @Bean
    public TestBean testBean() {
        return new TestBean();
    }

    @Bean
    public TestSetupModule noMapperTestSetupModule() {
        return new TestSetupModule().addSubTypes(OrderDto.class);
    }

    private static NewTopic topic(String name) {
        return new NewTopic(name, 1, (short) 1);
    }
}
