package io.github.dimkich.integration.testing.execution.junit;

import io.github.dimkich.integration.testing.container.probe.ContainerProbe;
import io.github.dimkich.integration.testing.execution.StubBean;
import io.github.dimkich.integration.testing.execution.StubConstruction;
import io.github.dimkich.integration.testing.execution.StubStaticMethods;
import io.github.dimkich.integration.testing.expression.PointcutRegistry;
import io.github.dimkich.integration.testing.initialization.Failure;
import io.github.dimkich.integration.testing.instrumentation.InstrumentationManager;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.Getter;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

/**
 * JUnit 5 extension that prepares and tears down the integration-testing
 * environment for {@link SpringBootTest}-based tests.
 *
 * <p>Annotated with {@link Order @Order(Integer.MIN_VALUE)} so it is guaranteed
 * to run <b>before</b> {@code SpringExtension}. Without this, a scenario is
 * possible where {@code SpringExtension.beforeAll} creates the Spring context
 * before {@link InstrumentationManager#install(Class)} has populated
 * {@link InstrumentationManager#getActivePlugins()} — and plugins that inspect
 * active instrumentation while the context is being built (for example
 * {@code KafkaInFlightAgent.isInflightActive()} inside
 * {@code KafkaConfig.PostProcessor}) would silently observe an empty list.
 *
 * <p>The ordering is not guaranteed by the JUnit specification nor by source
 * order of annotations on the test class — {@code @Order} removes that
 * dependency. {@code afterAll} callbacks are invoked in reverse order, so the
 * instrumentation teardown in {@link #afterAll} runs after the Spring context is
 * closed rather than before it.
 *
 * <p>The extension also records the test class, so module container providers can check
 * whether the running test uses their enabling annotation before starting containers.
 */
@Order(Integer.MIN_VALUE)
public class JunitExtension implements BeforeAllCallback, AfterAllCallback {
    @Getter
    private static List<StubBean> beanStubs = List.of();
    @Getter
    private static List<StubConstruction> constructionStubs = List.of();
    @Getter
    private static List<StubStaticMethods> staticMethodStubs = List.of();
    @Getter
    private static SpringBootTest springBootTest;

    @Getter
    private static Class<?> currentTestClass;

    @Override
    public void beforeAll(ExtensionContext context) {
        TestTimings.classStarted();
        Class<?> testClass = context.getRequiredTestClass();
        springBootTest = testClass.getAnnotation(SpringBootTest.class);
        if (springBootTest == null) {
            throw new IllegalStateException("No SpringBootTest Annotation found");
        }
        currentTestClass = testClass;
        long setupStart = TestTimings.start();
        ClassSetup setup = ClassSetup.take(testClass);
        if (setup == null) {
            setup = ClassSetup.create(testClass);
        }
        setup.await();
        TestTimings.stop("startup.setup.wait", setupStart);

        beanStubs = List.of(testClass.getAnnotationsByType(StubBean.class));
        constructionStubs = List.of(testClass.getAnnotationsByType(StubConstruction.class));
        staticMethodStubs = List.of(testClass.getAnnotationsByType(StubStaticMethods.class));
        TestTimings.mark("class.before-all.end");
    }

    @Override
    public void afterAll(ExtensionContext context) {
        TestTimings.mark("class.after-all.start");
        long releaseStart = TestTimings.start();
        ContainerProbe.afterTestClass(context.getRequiredTestClass());
        TestTimings.stop("teardown.containers", releaseStart);
        long clearStart = TestTimings.start();
        Failure failures = new Failure();
        failures.run(InstrumentationManager::clear);
        TestTimings.stop("teardown.instrumentation", clearStart);
        PointcutRegistry.clear();
        currentTestClass = null;
        beanStubs = List.of();
        constructionStubs = List.of();
        staticMethodStubs = List.of();
        TestTimings.mark("class.after-all.end");
        TestTimings.classEnded();
        failures.throwIfFailed();
    }
}
