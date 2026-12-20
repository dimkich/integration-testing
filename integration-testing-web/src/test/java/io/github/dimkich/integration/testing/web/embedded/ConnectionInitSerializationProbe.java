package io.github.dimkich.integration.testing.web.embedded;

import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.TestContainer;
import io.github.dimkich.integration.testing.TestCase;
import io.github.dimkich.integration.testing.format.json.JsonTestMapper;
import io.github.dimkich.integration.testing.format.xml.XmlTestMapper;
import io.github.dimkich.integration.testing.web.sse.SseConnect;
import io.github.dimkich.integration.testing.web.ws.WebSocketConnect;
import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * Checks XML and JSON serialization of connection declarations without the removed {@code clear}
 * attribute.
 */
@RequiredArgsConstructor
public class ConnectionInitSerializationProbe {
    private final XmlTestMapper xmlTestMapper;
    private final JsonTestMapper jsonTestMapper;

    /**
     * Serializes and deserializes an empty SSE declaration, a named SSE close declaration and an
     * empty WebSocket declaration.
     *
     * @return {@code ok} when the round trip preserves the declarations and omits {@code clear}
     * @throws Exception if serialization fails
     */
    public String roundTrip() throws Exception {
        TestContainer root = root();
        String xml = xmlTestMapper.getRootTestAsString(root);
        String json = jsonTestMapper.getRootTestAsString(root);
        if (xml.contains("clear=") || json.contains("\"clear\"")) {
            return "clear is serialized";
        }
        Test xmlBack = xmlTestMapper.unwrap().readValue(xml, Test.class);
        Test jsonBack = jsonTestMapper.unwrap().readValue(json, Test.class);
        if (declarationsMismatch(xmlBack)) {
            return "xml mismatch";
        }
        if (declarationsMismatch(jsonBack)) {
            return "json mismatch";
        }
        return "ok";
    }

    private TestContainer root() {
        TestContainer root = new TestContainer();
        root.setName("connections");
        TestCase testCase = new TestCase();
        testCase.setName("declarations");
        testCase.setParentTest(root);

        SseConnect emptySse = new SseConnect();
        SseConnect closeSse = new SseConnect();
        closeSse.setConnection("c1");
        WebSocketConnect closeWebSocket = new WebSocketConnect();
        closeWebSocket.setConnection("c2");
        List.of(emptySse, closeSse, closeWebSocket).forEach(init -> {
            init.setTest(testCase);
            testCase.getInits().add(init);
        });
        root.getSubTests().add(testCase);
        return root;
    }

    private boolean declarationsMismatch(Test test) {
        if (test.getSubTests().size() != 1) {
            return true;
        }
        List<?> inits = test.getSubTests().get(0).getInits();
        if (inits.size() != 3) {
            return true;
        }
        if (!(inits.get(0) instanceof SseConnect emptySse)) {
            return true;
        }
        if (emptySse.getConnection() != null || emptySse.getRequest() != null) {
            return true;
        }
        if (!(inits.get(1) instanceof SseConnect closeSse) || !"c1".equals(closeSse.getConnection())) {
            return true;
        }
        return !(inits.get(2) instanceof WebSocketConnect closeWebSocket)
                || !"c2".equals(closeWebSocket.getConnection())
                || closeWebSocket.getRequest() != null;
    }
}
