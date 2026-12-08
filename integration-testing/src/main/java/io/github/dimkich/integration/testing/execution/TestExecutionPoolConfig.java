package io.github.dimkich.integration.testing.execution;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes the session-scoped test execution pool as a Spring bean.
 * <p>
 * The container probe starts containers before Spring and uses the same pool instance. The pool is
 * stopped when the JUnit session closes, so a context must not own it: the bean is registered
 * without a destroy method.
 */
@Configuration
public class TestExecutionPoolConfig {

    /**
     * Returns the shared test execution pool.
     *
     * @return shared pool
     */
    @Bean(destroyMethod = "")
    public TestExecutionPool testExecutionPool() {
        return TestExecutionPool.instance();
    }
}
