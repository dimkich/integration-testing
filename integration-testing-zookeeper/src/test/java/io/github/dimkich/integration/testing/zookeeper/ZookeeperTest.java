package io.github.dimkich.integration.testing.zookeeper;

import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.execution.StubBean;
import io.github.dimkich.integration.testing.execution.StubConstruction;
import org.apache.zookeeper.ZooKeeper;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.stream.Stream;

@EnableTestZookeeper
@ActiveProfiles("test")
@SpringBootTest(classes = ZookeeperTestConfig.class)
@StubBean(name = "zkZookeeperClient", spy = true,
        methods = {"getData", "getChildren", "readLevel", "readNodes", "exists", "create", "setData",
                "delete", "applyMutations", "sync", "close"})
@StubConstruction(name = "zooKeeper", stubClass = ZooKeeper.class, spy = true,
        methods = {"getChildren", "getData", "create", "setData", "delete", "sync", "close", "addAuthInfo"})
public class ZookeeperTest {

    private final DynamicTestBuilder dynamicTestBuilder;

    @Autowired
    public ZookeeperTest(DynamicTestBuilder dynamicTestBuilder) {
        this.dynamicTestBuilder = dynamicTestBuilder;
    }

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("zookeeper.xml");
    }
}
