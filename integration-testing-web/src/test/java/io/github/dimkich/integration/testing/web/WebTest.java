package io.github.dimkich.integration.testing.web;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.web.miniapp.MiniApi;
import io.github.dimkich.integration.testing.web.miniapp.MiniApplication;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.stream.Stream;

@EnableTestWeb(
        httpClients = @EnableTestWeb.HttpClient(baseUrl = "http://localhost"),
        openApis = {
                @EnableTestWeb.OpenApi(apiClass = MiniApi.class, beanName = "miniApi",
                        basePath = "http://localhost"),
                @EnableTestWeb.OpenApi(apiClass = MiniApi.class, beanName = "miniApiNoBasePath"),
                @EnableTestWeb.OpenApi(apiClass = MiniApi.class, beanName = "miniApiExternal",
                        restTemplateBeanName = "externalRestTemplate")
        },
        restTemplates = @EnableTestWeb.RestTemplate(beanName = "miniRestTemplate",
                basePath = "http://localhost"))
@SpringBootTest(classes = {MiniApplication.class, WebTestConfig.class},
        webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class WebTest {
    @Autowired
    private DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("web.xml");
    }
}
