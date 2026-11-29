package io.github.dimkich.integration.testing.message;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.date.time.DateTimeConfig;
import io.github.dimkich.integration.testing.format.xml.XmlConfig;
import io.github.dimkich.integration.testing.format.xml.XmlTestMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = {XmlConfig.class, ExceptionMessageSerializationTest.Config.class, DateTimeConfig.class})
class ExceptionMessageSerializationTest {
    private final XmlMapper xmlMapper;

    @Autowired
    ExceptionMessageSerializationTest(XmlTestMapper xmlTestMapper) {
        xmlMapper = xmlTestMapper.unwrap();
    }

    @Test
    void normalizesJacksonSourceAndKnownProperties() throws JsonProcessingException {
        String message = "Unrecognized field \"x\" (class com.example.Dto), not marked as ignorable "
                + "(2 known properties: \"a\", \"b\"]) at [Source: (byte[])\"{}\"; line: 1, column: 2] "
                + "(through reference chain: com.example.Dto[\"x\"])";

        assertThat(write(new ExceptionDto("UnrecognizedPropertyException", message)))
                .contains("(2 known properties: \"a\", \"b\")")
                .doesNotContain("at [Source:");
    }

    @Test
    void leavesCanonicalJacksonMessageUnchanged() throws JsonProcessingException {
        String message = "Unrecognized field \"x\" (class com.example.Dto), not marked as ignorable "
                + "(2 known properties: \"a\", \"b\") (through reference chain: com.example.Dto[\"x\"])";

        assertThat(write(new ExceptionDto("UnrecognizedPropertyException", message)))
                .contains(message);
    }

    @Test
    void removesSpringRequestInformation() throws JsonProcessingException {
        String message = "400 Bad Request on GET request for \"/api/x\": \"body\"";

        assertThat(write(new ExceptionDto("BadRequest", message)))
                .contains("400 Bad Request: \"body\"")
                .doesNotContain("on GET request");
    }

    @Test
    void removesRedissonChannelInformation() throws JsonProcessingException {
        String message = "Unable to connect to Redis server: localhost/127.0.0.1:6379 . channel: [id: 0x123]";

        assertThat(write(new ExceptionDto("RedisConnectionException", message)))
                .contains("Unable to connect to Redis server: localhost/127.0.0.1:6379")
                .doesNotContain("channel: [id:");
    }

    @Test
    void appliesUserRegisteredRule() throws JsonProcessingException {
        assertThat(write(new ExceptionDto("IllegalStateException", "failed with secret-token")))
                .contains("failed with ***")
                .doesNotContain("secret-token");
    }

    @Test
    void normalizesRawThrowableMessages() throws JsonProcessingException {
        RuntimeException exception = new RuntimeException(
                "Unrecognized token 'x' at [Source: (String)\"x\"; line: 1, column: 1] secret-token");

        assertThat(write(exception))
                .doesNotContain("at [Source:")
                .doesNotContain("secret-token")
                .contains("***");
    }

    private String write(Object value) throws JsonProcessingException {
        return xmlMapper.writerFor(value.getClass()).writeValueAsString(value);
    }

    @Configuration
    static class Config {
        @Bean
        TestSetupModule exceptionMessageTestModule() {
            return new TestSetupModule()
                    .addExceptionMessageNormalizer(ExceptionMessageNormalizers.jackson())
                    .addExceptionMessageNormalizer(ExceptionMessageNormalizers.springHttp())
                    .addExceptionMessageNormalizer(ExceptionMessageNormalizers.redissonChannel())
                    .addExceptionMessageNormalizer(message -> message.replace("secret-token", "***"));
        }
    }
}
