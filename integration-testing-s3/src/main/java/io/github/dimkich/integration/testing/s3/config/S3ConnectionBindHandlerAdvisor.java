package io.github.dimkich.integration.testing.s3.config;

import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindHandlerAdvisor;
import org.springframework.boot.context.properties.bind.AbstractBindHandler;
import org.springframework.boot.context.properties.bind.BindContext;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;

/**
 * Makes Spring Boot bind a connection map entry from the published endpoint properties
 * instead of an empty direct property.
 * <p>
 * A connection declared without any child keys is serialized by the YAML loader as an empty
 * direct property, for example {@code integration.testing.s3.connections.minio = ""}. Boot 4.2
 * binds this property to an empty connection and then does not apply the endpoint properties
 * published by the container bootstrap ({@code host}, {@code port}, credentials and so on),
 * which are descendants of the same name. The advisor forbids the direct property for an
 * {@link S3ConnectionProperties} target, so the binder always descends into the children.
 * <p>
 * The direct property is still considered handled: the map entry binds successfully from its
 * descendants, so strict unknown-field checking stays enabled.
 */
class S3ConnectionBindHandlerAdvisor implements ConfigurationPropertiesBindHandlerAdvisor {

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
            if (resolved == null || !S3ConnectionProperties.class.isAssignableFrom(
                    resolved.getType().resolve(Object.class))) {
                return resolved;
            }
            return resolved.withBindRestrictions(Bindable.BindRestriction.NO_DIRECT_PROPERTY);
        }
    }
}
