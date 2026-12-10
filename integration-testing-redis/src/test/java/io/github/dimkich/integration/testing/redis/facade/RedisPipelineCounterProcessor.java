package io.github.dimkich.integration.testing.redis.facade;

import io.github.dimkich.integration.testing.redis.client.RedisClient;
import lombok.NonNull;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

/**
 * Test-only post-processor that wraps every framework {@link RedisClient} in
 * {@link RedisPipelineCounter}, so XML tests can assert that an operation opens no pipeline.
 */
@Component
public class RedisPipelineCounterProcessor implements BeanPostProcessor {
    @Override
    public Object postProcessAfterInitialization(@NonNull Object bean, @NonNull String beanName) {
        if (bean instanceof RedisClient client && beanName.endsWith("RedisClient")
                && !(bean instanceof RedisPipelineCounter)) {
            return new RedisPipelineCounter(client);
        }
        return bean;
    }
}
