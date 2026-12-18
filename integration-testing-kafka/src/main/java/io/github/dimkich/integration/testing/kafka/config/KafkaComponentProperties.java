package io.github.dimkich.integration.testing.kafka.config;

import io.github.dimkich.integration.testing.serde.SerdeRoleCollector;
import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

/**
 * Serde configuration of a single Kafka record component ({@code key} or {@code value}): the
 * core serde properties plus Spring Kafka type-info settings and native Kafka
 * {@code configure(Map)} properties for a fully qualified class name source.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class KafkaComponentProperties extends StandardSerdeProperties {
    private Boolean addTypeInfoHeaders;
    private Boolean useTypeInfoHeaders;
    private String trustedPackages;
    private Map<String, Object> properties;

    @Override
    public void reportRoles(SerdeRoleCollector collector) {
        super.reportRoles(collector);
        if (properties != null) {
            collector.addTypeOption("properties");
        }
    }
}
