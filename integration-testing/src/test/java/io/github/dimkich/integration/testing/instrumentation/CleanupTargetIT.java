package io.github.dimkich.integration.testing.instrumentation;

import io.github.dimkich.integration.testing.IntegrationTesting;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;

/**
 * Test class executed by {@link InstrumentationCleanupTest} through the JUnit Platform launcher.
 * <p>
 * The class name matches the {@code *IT} pattern, which is not run by Surefire, so the class is not
 * executed directly.
 */
@IntegrationTesting
@SpringBootTest(classes = CleanupTargetIT.Config.class)
public class CleanupTargetIT {
    @Test
    @SuppressWarnings("EmptyMethod")
    void passes() {
    }

    @Configuration
    static class Config {
    }
}
