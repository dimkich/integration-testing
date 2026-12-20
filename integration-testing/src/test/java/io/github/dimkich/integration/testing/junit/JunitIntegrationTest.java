package io.github.dimkich.integration.testing.junit;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonValue;
import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.IntegrationTesting;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.TestCase;
import io.github.dimkich.integration.testing.assertion.FileAssertion;
import io.github.dimkich.integration.testing.assertion.FileComparisonFailure;
import io.github.dimkich.integration.testing.execution.TestExecutor;
import io.github.dimkich.integration.testing.format.CompositeTestMapper;
import io.github.dimkich.integration.testing.initialization.InitializationService;
import io.github.dimkich.integration.testing.message.TestMessages;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.junit.platform.engine.DiscoverySelector;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectUniqueId;

@IntegrationTesting
@SpringBootTest(classes = JunitIntegrationTest.Config.class,
        properties = "integration.testing.assertion=File")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class JunitIntegrationTest {
    private final DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("junit/junitIntegration.xml");
    }

    @Configuration
    static class Config {
        @Bean
        TestSetupModule module() {
            return new TestSetupModule().addSubTypes(Selector.class.getAnnotation(JsonSubTypes.class));
        }

        @Bean
        TestLauncher launcher() {
            return new TestLauncher();
        }

        @Bean
        CleanupProbe cleanupProbe(CompositeTestMapper mapper, TestExecutor testExecutor) {
            return new CleanupProbe(mapper, testExecutor);
        }
    }

    @RequiredArgsConstructor
    public static class CleanupProbe {
        private static final String MEMORY_CLEANUP_ENABLED = "junit.platform.execution.memory.cleanup.enabled";
        private static final String MEMORY_CLEANUP_LISTENER =
                "org.junit.platform.launcher.core.MemoryCleanupListener";

        private final CompositeTestMapper mapper;
        private final TestExecutor testExecutor;

        public Map<String, Object> state() throws Exception {
            boolean junitCleanup = launchSimpleTestAndCheckMemoryCleanup();
            SimpleTest simpleTest = SimpleTest.getInstance();
            ApplicationContext context = simpleTest.getApplicationContext();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("inits", initializationState(context.getBean(InitializationService.class)));
            result.put("executor", executorState(context.getBean(TestExecutor.class)));
            result.put("messages", messagesState(context.getBean(TestMessages.class)));
            result.put("fileAssertion", fileAssertionState());
            Map<String, Object> junit = new LinkedHashMap<>();
            junit.put("memoryCleanup", junitCleanup);
            result.put("junit", junit);
            simpleTest.clear();
            return result;
        }

        private boolean launchSimpleTestAndCheckMemoryCleanup() {
            boolean supported = isMemoryCleanupSupported();
            AtomicLong identifiers = new AtomicLong(-1);
            Launcher launcher = LauncherFactory.create();
            if (supported) {
                launcher.registerTestExecutionListeners(new TestExecutionListener() {
                    @Override
                    @SuppressWarnings("NullableProblems")
                    public void testPlanExecutionFinished(TestPlan testPlan) {
                        identifiers.set(testPlan.countTestIdentifiers(TestIdentifier::isTest));
                    }
                });
            }
            launcher.execute(LauncherDiscoveryRequestBuilder.request()
                    .selectors(selectClass(SimpleTest.class))
                    .build());
            return !supported
                    || ("true".equals(System.getProperty(MEMORY_CLEANUP_ENABLED)) && identifiers.get() == 0);
        }

        private static boolean isMemoryCleanupSupported() {
            try {
                Class.forName(MEMORY_CLEANUP_LISTENER, false, CleanupProbe.class.getClassLoader());
                return true;
            } catch (ClassNotFoundException e) {
                return false;
            }
        }

        private static Map<String, Object> initializationState(InitializationService initializationService) {
            List<?> initSetups = Objects.requireNonNull(
                    (List<?>) ReflectionTestUtils.getField(initializationService, "initSetups"));
            int stateStack = 0;
            int testStack = 0;
            int initsToStatesCache = 0;
            int containerInits = 0;
            int caseInits = 0;
            int partInits = 0;
            int leafInits = 0;
            int testInitsElements = 0;
            int testInitsSegments = 0;
            int currentStates = 0;
            for (Object setup : initSetups) {
                Object builder = Objects.requireNonNull(ReflectionTestUtils.getField(setup, "stateBuilder"));
                Object states = Objects.requireNonNull(ReflectionTestUtils.getField(builder, "states"));
                stateStack += size(ReflectionTestUtils.getField(states, "stateStack"));
                testStack += size(ReflectionTestUtils.getField(states, "testStack"));
                initsToStatesCache += size(ReflectionTestUtils.getField(states, "initsToStatesCache"));
                containerInits += cursorSize(ReflectionTestUtils.getField(builder, "testContainerInits"));
                caseInits += cursorSize(ReflectionTestUtils.getField(builder, "testCaseInits"));
                partInits += cursorSize(ReflectionTestUtils.getField(builder, "testPartInits"));
                leafInits += cursorSize(ReflectionTestUtils.getField(builder, "testLeafInits"));
                Object testInits = Objects.requireNonNull(ReflectionTestUtils.getField(builder, "testInits"));
                testInitsElements += size(ReflectionTestUtils.getField(testInits, "elements"));
                testInitsSegments += size(ReflectionTestUtils.getField(testInits, "segmentData"));
                if (ReflectionTestUtils.getField(states, "currentState") != null) {
                    currentStates++;
                }
            }
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("stateStack", stateStack);
            state.put("testStack", testStack);
            state.put("initsToStatesCache", initsToStatesCache);
            state.put("containerInits", containerInits);
            state.put("caseInits", caseInits);
            state.put("partInits", partInits);
            state.put("leafInits", leafInits);
            state.put("testInitsElements", testInitsElements);
            state.put("testInitsSegments", testInitsSegments);
            state.put("currentStates", currentStates);
            return state;
        }

        private static int cursorSize(Object cursorStack) {
            return size(ReflectionTestUtils.getField(cursorStack, "elements"));
        }

        private static Map<String, Object> executorState(TestExecutor testExecutor) {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("test", String.valueOf(ReflectionTestUtils.getField(testExecutor, "test")));
            state.put("lastTest", String.valueOf(ReflectionTestUtils.getField(testExecutor, "lastTest")));
            state.put("expectedOutboundMessages",
                    String.valueOf(ReflectionTestUtils.getField(testExecutor, "expectedOutboundMessages")));
            return state;
        }

        private static Map<String, Object> messagesState(TestMessages testMessages) {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("messages", size(ReflectionTestUtils.getField(testMessages, "messages")));
            state.put("inboundIdentities",
                    size(ReflectionTestUtils.getField(testMessages, "inboundIdentities")));
            return state;
        }

        private Map<String, Object> fileAssertionState() throws Exception {
            FileAssertion assertion = new FileAssertion(mapper);
            assertion.setExecutor(testExecutor);
            TestCase expected = new TestCase();
            expected.setName("expected");
            TestCase actual = new TestCase();
            actual.setName("actual");
            TestCase otherRoot = new TestCase();
            otherRoot.setName("otherRoot");
            assertion.setExpected(expected);
            try {
                assertion.assertTestsEquals(actual);
            } catch (FileComparisonFailure ignored) {
                // mismatch fills the assertion state that has to be cleared
            }
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("mapAfterMismatch", size(ReflectionTestUtils.getField(assertion, "map")));
            state.put("initializedAfterMismatch", size(ReflectionTestUtils.getField(assertion, "initialized")));
            assertion.setExpected(otherRoot);
            state.put("mapAfterRootChange", size(ReflectionTestUtils.getField(assertion, "map")));
            state.put("initializedAfterRootChange",
                    size(ReflectionTestUtils.getField(assertion, "initialized")));
            try {
                assertion.assertTestsEquals(actual);
            } catch (FileComparisonFailure ignored) {
                // restore the filled state before calling afterTests
            }
            state.put("mapBeforeAfterTests", size(ReflectionTestUtils.getField(assertion, "map")));
            assertion.afterTests(otherRoot);
            state.put("mapAfterAfterTests", size(ReflectionTestUtils.getField(assertion, "map")));
            state.put("initializedAfterAfterTests",
                    size(ReflectionTestUtils.getField(assertion, "initialized")));
            state.put("expectedAfterAfterTests",
                    String.valueOf(ReflectionTestUtils.getField(assertion, "expected")));
            state.put("expectedStrAfterAfterTests",
                    String.valueOf(ReflectionTestUtils.getField(assertion, "expectedStr")));
            state.put("rootAfterAfterTests", String.valueOf(ReflectionTestUtils.getField(assertion, "root")));
            return state;
        }

        private static int size(Object value) {
            if (value instanceof Collection<?> collection) {
                return collection.size();
            }
            if (value instanceof Map<?, ?> map) {
                return map.size();
            }
            throw new IllegalStateException("Unsupported value: " + value);
        }
    }

    public static class TestLauncher {
        public List<String> execute(List<Selector> selectors) {
            LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                    .selectors(selectors.stream().map(Selector::toSelector).collect(Collectors.toList()))
                    .build());
            List<String> result = new ArrayList<>(SimpleTest.getInstance().getExecutedTests());
            SimpleTest.getInstance().clear();
            return result;
        }

        public List<String> filter(Set<String> names) throws ClassNotFoundException {
            SimpleTest.setFilter(t -> names.contains(t.getName()));
            LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                    .selectors(new ClassSelector(SimpleTest.class.getName()).toSelector())
                    .build());
            List<String> result = new ArrayList<>(SimpleTest.getInstance().getExecutedTests());
            SimpleTest.getInstance().clear();
            return result;
        }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes({
            @JsonSubTypes.Type(value = ClassSelector.class, name = "SelClass"),
            @JsonSubTypes.Type(value = UniqueIdSelector.class, name = "SelUniqueId"),
    })
    public interface Selector {
        DiscoverySelector toSelector();
    }

    @Getter
    static class ClassSelector implements Selector {
        @JsonValue
        private final Class<?> javaClass;

        public ClassSelector(String javaClass) throws ClassNotFoundException {
            this.javaClass = Class.forName(javaClass);
        }

        @Override
        public DiscoverySelector toSelector() {
            return selectClass(javaClass);
        }
    }

    @Getter
    static class UniqueIdSelector implements Selector {
        @JsonValue
        private final String selector;

        public UniqueIdSelector(String selector) {
            this.selector = selector;
        }

        @Override
        public DiscoverySelector toSelector() {
            return selectUniqueId("[engine:junit-jupiter]/" +
                    "[class:" + SimpleTest.class.getName() + "]" +
                    "/[test-factory:tests()]/" + selector);
        }
    }
}
