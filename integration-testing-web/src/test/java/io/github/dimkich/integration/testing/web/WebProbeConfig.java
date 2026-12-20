package io.github.dimkich.integration.testing.web;

import io.github.dimkich.integration.testing.web.client.TestHttpClients;
import io.github.dimkich.integration.testing.web.config.WebConfiguration;
import io.github.dimkich.integration.testing.web.embedded.ConnectionInitSerializationProbe;
import io.github.dimkich.integration.testing.web.embedded.MiniConnectionProbe;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import io.github.dimkich.integration.testing.web.sse.SseOrderingProbe;
import io.github.dimkich.integration.testing.web.connection.StreamingConnections;
import io.github.dimkich.integration.testing.format.json.JsonTestMapper;
import io.github.dimkich.integration.testing.format.xml.XmlTestMapper;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Bean shared by web test classes that call client connection APIs directly.
 */
@TestConfiguration
@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
public class WebProbeConfig {
    @Bean
    MiniConnectionProbe miniConnectionProbe(StreamingConnections connections, TestHttpClients clients,
                                            WebServerManager manager, WebConfiguration configuration) {
        return new MiniConnectionProbe(connections, clients, manager, configuration);
    }

    @Bean
    SseOrderingProbe miniSseOrderingProbe(StreamingConnections connections, TestHttpClients clients) {
        return new SseOrderingProbe(connections, clients);
    }

    @Bean
    ConnectionInitSerializationProbe connectionInitSerializationProbe(XmlTestMapper xmlTestMapper,
                                                                      JsonTestMapper jsonTestMapper) {
        return new ConnectionInitSerializationProbe(xmlTestMapper, jsonTestMapper);
    }
}
