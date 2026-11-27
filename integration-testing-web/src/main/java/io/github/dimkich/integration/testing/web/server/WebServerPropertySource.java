package io.github.dimkich.integration.testing.web.server;

import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * Environment property source with actual web server ports and URLs.
 */
public class WebServerPropertySource extends MapPropertySource {
    public static final String NAME = "integration.testing.web.servers";

    public WebServerPropertySource(Map<String, Object> source) {
        super(NAME, source);
    }
}
