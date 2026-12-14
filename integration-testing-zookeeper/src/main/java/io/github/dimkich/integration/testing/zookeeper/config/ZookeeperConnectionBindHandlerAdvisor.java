package io.github.dimkich.integration.testing.zookeeper.config;

import org.springframework.boot.context.properties.ConfigurationPropertiesBindHandlerAdvisor;
import org.springframework.boot.context.properties.bind.AbstractBindHandler;
import org.springframework.boot.context.properties.bind.BindContext;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;

/**
 * Makes Spring Boot bind a connection map entry from the endpoint properties published by the
 * container bootstrap instead of an empty direct property.
 * <p>
 * A connection declared without child keys is serialized by the YAML loader as an empty direct
 * property. The advisor forbids the direct property for a connection target, so the binder always
 * descends into the children published by the probe.
 */
class ZookeeperConnectionBindHandlerAdvisor implements ConfigurationPropertiesBindHandlerAdvisor {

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
            if (resolved == null || !ZookeeperConnectionProperties.class.isAssignableFrom(
                    resolved.getType().resolve(Object.class))) {
                return resolved;
            }
            return resolved.withBindRestrictions(Bindable.BindRestriction.NO_DIRECT_PROPERTY);
        }
    }
}
