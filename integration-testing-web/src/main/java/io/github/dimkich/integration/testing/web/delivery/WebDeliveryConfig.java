package io.github.dimkich.integration.testing.web.delivery;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes the delivery trackers as Spring beans.
 * <p>
 * The trackers are process-wide because instrumentation hooks reach them through
 * {@link WebDelivery}; the beans only make the dependency explicit for runtime collaborators.
 */
@Configuration
public class WebDeliveryConfig {

    /**
     * @return delivery state of SSE subscriptions
     */
    @Bean
    SseDelivery sseDelivery() {
        return WebDelivery.sseDelivery();
    }

    /**
     * @return delivery state of WebSocket connections
     */
    @Bean
    WsDelivery wsDelivery() {
        return WebDelivery.wsDelivery();
    }
}
