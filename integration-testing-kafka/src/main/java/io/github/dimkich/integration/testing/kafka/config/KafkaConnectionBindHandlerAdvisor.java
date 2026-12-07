package io.github.dimkich.integration.testing.kafka.config;

import org.springframework.boot.context.properties.ConfigurationPropertiesBindHandlerAdvisor;
import org.springframework.boot.context.properties.bind.AbstractBindHandler;
import org.springframework.boot.context.properties.bind.BindContext;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;

/**
 * Makes Spring Boot bind a connection map entry from the published broker properties instead of
 * an empty direct property.
 * <p>
 * A connection declared without any child keys is serialized by the YAML loader as an empty
 * direct property, for example {@code integration.testing.kafka.connections.kafka1 = ""}. Boot
 * then binds this property to an empty connection and does not apply the endpoint properties
 * published by the container bootstrap ({@code bootstrap-servers}, {@code host} and so on),
 * which are descendants of the same name. The advisor forbids the direct property for a
 * {@link KafkaConnectionBaseProperties} target, so the binder always descends into the children.
 * <p>
 * The direct property is still considered handled: the map entry binds successfully from its
 * descendants, so strict unknown-field checking stays enabled.
 */
class KafkaConnectionBindHandlerAdvisor implements ConfigurationPropertiesBindHandlerAdvisor {

    @Override
    public BindHandler apply(BindHandler bindHandler) {
        return new ConnectionBindHandler(bindHandler);
    }

    private static final class ConnectionBindHandler extends AbstractBindHandler {

        private ConnectionBindHandler(BindHandler delegate) {
            super(delegate);
        }

        @Override
        public <T> Bindable<T> onStart(ConfigurationPropertyName name, Bindable<T> target, BindContext context) {
            Bindable<T> resolved = super.onStart(name, target, context);
            if (resolved == null || !KafkaConnectionBaseProperties.class.isAssignableFrom(
                    resolved.getType().resolve(Object.class))) {
                return resolved;
            }
            return resolved.withBindRestrictions(Bindable.BindRestriction.NO_DIRECT_PROPERTY);
        }
    }
}
