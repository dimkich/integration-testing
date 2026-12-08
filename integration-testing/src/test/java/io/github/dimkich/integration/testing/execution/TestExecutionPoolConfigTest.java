package io.github.dimkich.integration.testing.execution;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

class TestExecutionPoolConfigTest {

    @Test
    void exposesSharedPool() {
        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext(TestExecutionPoolConfig.class)) {
            assertThat(context.getBean(TestExecutionPool.class))
                    .isSameAs(TestExecutionPool.instance());
        }
    }
}
