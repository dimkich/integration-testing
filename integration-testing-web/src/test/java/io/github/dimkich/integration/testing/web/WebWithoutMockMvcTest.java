package io.github.dimkich.integration.testing.web;

import io.github.dimkich.integration.testing.web.miniapp.MiniApplication;
import io.github.dimkich.integration.testing.web.miniapp.MiniHttpClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests a test class that does not create a {@code MockMvc} bean: in the MOCK environment the
 * test HTTP client cannot dispatch a request and reports a clear error.
 */
@EnableTestWeb(httpClients = @EnableTestWeb.HttpClient(baseUrl = "http://localhost"))
@SpringBootTest(classes = MiniApplication.class, webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class WebWithoutMockMvcTest {
    @Autowired
    private MiniHttpClient miniHttpClient;

    @Test
    void requestFailsWithoutMockMvc() {
        assertThatThrownBy(() -> miniHttpClient.get("/api/infer-json"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MockMvc bean is required in the MOCK web environment");
    }
}
