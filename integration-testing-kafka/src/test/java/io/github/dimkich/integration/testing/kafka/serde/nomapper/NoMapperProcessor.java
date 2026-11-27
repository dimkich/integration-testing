package io.github.dimkich.integration.testing.kafka.serde.nomapper;

import io.github.dimkich.integration.testing.kafka.serde.ReceivedMessageStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Headers;
import org.springframework.messaging.handler.annotation.Payload;

import java.util.Map;

@Slf4j
@RequiredArgsConstructor
public class NoMapperProcessor {

    private final ReceivedMessageStorage receivedMessageStorage;

    @KafkaListener(topics = "json-spring-json-no-mapper-in", groupId = "no-mapper-group",
            containerFactory = "textListenerContainerFactory")
    public void listenJson(@Payload(required = false) String payload,
                           @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                           @Headers Map<String, Object> headers) {
        log.debug("listenJson: received [key={}, payload={}]", key, payload);
        receivedMessageStorage.storeReceived("json-spring-json-no-mapper-in", key, payload, headers);
    }

    @KafkaListener(topics = "xml-spring-xml-no-mapper-in", groupId = "no-mapper-group",
            containerFactory = "textListenerContainerFactory")
    public void listenXml(@Payload(required = false) String payload,
                          @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                          @Headers Map<String, Object> headers) {
        log.debug("listenXml: received [key={}, payload={}]", key, payload);
        receivedMessageStorage.storeReceived("xml-spring-xml-no-mapper-in", key, payload, headers);
    }
}
