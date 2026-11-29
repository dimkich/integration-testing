package io.github.dimkich.integration.testing.util;

import java.io.File;
import java.net.URL;

public class TestUtils {
    /**
     * System property that overrides the test resource root. It is used when tests are
     * compiled and run outside their own Maven module, for example by a compatibility
     * harness that keeps the library test sources in place.
     */
    public static final String TEST_RESOURCES_PROPERTY = "integration.testing.test-resources";

    public static File getTestResourceFile(String path) {
        String configuredRoot = System.getProperty(TEST_RESOURCES_PROPERTY);
        if (configuredRoot != null) {
            return new File(configuredRoot, path);
        }
        URL resource = TestUtils.class.getClassLoader().getResource(".");
        if (resource == null) {
            throw new IllegalStateException("Test resource directory is not found");
        }
        return new File(resource.getFile() + "../../src/test/resources/" + path);
    }
}
