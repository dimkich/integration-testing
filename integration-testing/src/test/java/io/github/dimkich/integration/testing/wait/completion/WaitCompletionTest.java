package io.github.dimkich.integration.testing.wait.completion;

import eu.ciechanowiec.sneakyfun.SneakyRunnable;
import io.github.dimkich.integration.testing.DynamicTestBuilder;
import io.github.dimkich.integration.testing.TestDataStorage;
import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.instrumentation.RepeatInstrumentation;
import io.github.dimkich.integration.testing.storage.diff.model.DiffEntry;
import io.github.dimkich.integration.testing.wait.completion.future.like.FutureLike5Consumer;
import io.github.dimkich.integration.testing.wait.completion.future.like.FutureLikeTracker;
import io.github.dimkich.integration.testing.wait.completion.method.counting.MethodCountingTracker;
import io.github.dimkich.integration.testing.wait.completion.method.pair.MethodPair21;
import io.github.dimkich.integration.testing.wait.completion.method.pair.MethodPair22;
import io.github.dimkich.integration.testing.wait.completion.method.pair.MethodPairTracker;
import io.github.dimkich.integration.testing.wait.completion.queue.like.QueueLikeFunction6;
import lombok.Data;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static io.github.dimkich.integration.testing.wait.completion.WaitCompletionTest.*;

@FutureLikeAwait(pointcut = "t.name('" + FL + ".FutureLike1') && m.isConstructor()",
        when = "o.isSameClass(" + FL + ".FutureLike1.class)", await = "o.call('await')")
@FutureLikeAwait(pointcut = "t.name('" + FL + ".FutureLike2') && m.isConstructor()", await = "o.call('await')")
@FutureLikeAwait(pointcut = "t.packageStartsWith('" + FL + "') && m.ann('" + FL + ".FutureLike3Ann')", await = "o.call('await')")
@FutureLikeAwait(pointcut = "t.name('" + FL + ".FutureLike4') " +
        "&& t.ann('" + FL + ".FutureLike4Ann') && m.isConstructor()", await = "o.call('await')",
        when = "o.get().getClass().isAnnotationPresent(" + FL + ".FutureLike4Ann.class)")
@FutureLikeAwait(pointcut = "t.inherits('" + FL + ".FutureLike5') && m.name('create') " +
        "&& m.ann('" + FL + ".FutureLike5Ann')", awaitConsumer = FutureLike5Consumer.class)
@FutureLikeAwait(pointcut = "t.name('" + FL + ".FutureLike6') && m.name('create')", await = "o.call('await')")
@FutureLikeAwait(pointcut = "t.name('" + FL + ".FutureLike7') && m.name('create')", await = "o.call('await')")
@FutureLikeAwait(pointcut = "t.name('" + FL + ".FutureLike8') && m.isConstructor()", await = "o.call('await')")
@MethodCountingAwait(pointcut = "t.name('" + MC + ".MethodCounting1') && m.name('method')",
        when = "o.isSameClass(" + MC + ".MethodCounting1.class)")
@MethodCountingAwait(pointcut = "t.name('" + MC + ".MethodCounting2') && m.name('method')")
@MethodCountingAwait(pointcut = "t.name('" + MC + ".MethodCounting3') && m.name('method')",
        when = "o.isSameClass(" + MC + ".MethodCounting3Child1.class)")
@MethodCountingAwait(pointcut = "t.packageStartsWith('" + MC + "') && m.ann('" + MC + ".MethodCounting4Ann')")
@MethodCountingAwait(pointcut = "t.name('" + MC + ".MethodCounting51') && m.name('method')")
@MethodCountingAwait(pointcut = "t.name('" + MC + ".MethodCounting61') && m.name('method')")
@MethodCountingAwait(pointcut = "t.name('" + FL + ".FutureLike8Task') && m.name('method')")
@MethodPairAwait(startPointcut = "t.name('" + MP + ".MethodPair1') && m.name('method')",
        startWhen = "o.isSameClass(" + MP + ".MethodPair1Child1.class)",
        endPointcut = "t.name('" + MP + ".MethodPair1') && m.name('method')",
        endWhen = "o.isSameClass(" + MP + ".MethodPair1Child2.class)")
@MethodPairAwait(startPointcut = "t.name('" + MP + ".MethodPair21') && m.name('method')",
        endPointcut = "t.name('" + MP + ".MethodPair22') && m.name('method')")
@QueueLikeAwait(pointcut = "t.name('" + QL + ".QueueLike1') && m.isConstructor()",
        size = "o.call('taskCount').asInt()")
@QueueLikeAwait(pointcut = "t.name('" + QL + ".QueueLike2') && m.isConstructor()",
        when = "o.isSameClass(" + QL + ".QueueLike2.class)",
        size = "((Byte)o.call('taskCount').get()).intValue()")
@QueueLikeAwait(pointcut = "t.name('" + QL + ".QueueLike3') && m.isConstructor()",
        when = "o.isSameClass(" + QL + ".QueueLike3Child2.class)",
        size = "o.call('taskCount').asList().size()")
@QueueLikeAwait(pointcut = "t.packageStartsWith('" + QL + "') && t.ann('" + QL + ".QueueLike4Ann') && m.isConstructor()",
        when = "o.get().getClass().isAnnotationPresent(" + QL + ".QueueLike4Ann.class)",
        size = "o.call('taskCount').asInt()")
@QueueLikeAwait(pointcut = "t.name('" + QL + ".QueueLike5') && m.name('create')",
        size = "o.call('taskCount').asInt()")
@QueueLikeAwait(pointcut = "t.packageStartsWith('" + QL + "') && m.ann('" + QL + ".QueueLike6Ann')",
        sizeFunction = QueueLikeFunction6.class)
@RepeatInstrumentation({FL, MC, MP, QL})
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@SpringBootTest(classes = WaitCompletionTest.Config.class)
public class WaitCompletionTest {
    static final String pkg = "io.github.dimkich.integration.testing.wait.completion";
    static final String FL = pkg + ".future.like";
    static final String MC = pkg + ".method.counting";
    static final String MP = pkg + ".method.pair";
    static final String QL = pkg + ".queue.like";
    private static final int STORAGE_COUNT = 6;
    private final DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("wait.completion/waitCompletion.xml");
    }

    @Configuration
    @Import(Reflection.class)
    static class Config {
        @Bean
        TestSetupModule module() {
            return new TestSetupModule().addSubTypes(Method.class).addSubTypes(pkg);
        }

        @Bean
        LoopProbe loopProbe() {
            return new LoopProbe();
        }

        @Bean
        CyclicBarrier storageDiffBarrier() {
            return new CyclicBarrier(STORAGE_COUNT);
        }

        @Bean
        TestDataStorage storage1(CyclicBarrier storageDiffBarrier) {
            return new BarrierStorage("storage-1", storageDiffBarrier);
        }

        @Bean
        TestDataStorage storage2(CyclicBarrier storageDiffBarrier) {
            return new BarrierStorage("storage-2", storageDiffBarrier);
        }

        @Bean
        TestDataStorage storage3(CyclicBarrier storageDiffBarrier) {
            return new BarrierStorage("storage-3", storageDiffBarrier);
        }

        @Bean
        TestDataStorage storage4(CyclicBarrier storageDiffBarrier) {
            return new BarrierStorage("storage-4", storageDiffBarrier);
        }

        @Bean
        TestDataStorage storage5(CyclicBarrier storageDiffBarrier) {
            return new BarrierStorage("storage-5", storageDiffBarrier);
        }

        @Bean
        TestDataStorage storage6(CyclicBarrier storageDiffBarrier) {
            return new BarrierStorage("storage-6", storageDiffBarrier);
        }
    }

    @RequiredArgsConstructor
    @Component(value = "reflection")
    public static class Reflection {
        private final WaitCompletionList waitCompletionList;
        private final LoopProbe loopProbe;

        public List<String> create(List<Class<?>> classes) throws Exception {
            return invoke(() -> {
                for (Class<?> cls : classes) {
                    cls.getConstructor().newInstance();
                }
            });
        }

        @SuppressWarnings("UnusedReturnValue")
        public List<String> invoke(List<Method> methods) throws Exception {
            return invoke(() -> {
                for (Method method : methods) {
                    Object o = method.getCls().getConstructor().newInstance();
                    try {
                        method.getCls().getMethod(method.getMethod()).invoke(o);
                    } catch (NoSuchMethodException e) {
                        java.lang.reflect.Method m = method.getCls().getDeclaredMethod(method.getMethod());
                        m.setAccessible(true);
                        m.invoke(o);
                    }
                }
            });
        }

        private List<String> invoke(SneakyRunnable<Exception> runnable) throws Exception {
            MethodCalls.reset();
            waitCompletionList.start();
            runnable.run();
            waitCompletionList.waitCompletion();
            List<String> result = MethodCalls.getMethods();
            result.sort(Comparator.naturalOrder());
            result.add("FutureLikeTracker.activeTasks = " + FutureLikeTracker.getActiveTasks());
            result.add("MethodCountingTracker.activeTasks = " + MethodCountingTracker.getActiveTasks());
            result.add("MethodPairTracker.activeTasks = " + MethodPairTracker.getActiveTasks());
            System.gc();
            return result;
        }

        /**
         * Starts a pair chain, opens a new activity window while it is still in flight and
         * checks that the counters are kept across the window boundary: the end of the old
         * chain must not drop the count of a chain started after the window was opened.
         *
         * @return the active task counts at the window boundary and after each chain end
         */
        public List<String> pairInFlightAcrossStart() {
            MethodCalls.reset();
            waitCompletionList.start();
            MethodPair21.method();
            waitCompletionList.start();
            List<String> result = new ArrayList<>();
            result.add("MethodPairTracker.activeTasks after start = " + MethodPairTracker.getActiveTasks());
            MethodPair21.method();
            MethodPair22.method();
            result.add("MethodPairTracker.activeTasks after old chain end = " + MethodPairTracker.getActiveTasks());
            MethodPair22.method();
            result.add("MethodPairTracker.activeTasks after new chain end = " + MethodPairTracker.getActiveTasks());
            waitCompletionList.waitCompletion();
            return result;
        }

        /**
         * Runs the given methods with a probe that reports activity for {@code rounds}
         * stabilization steps and returns the number of steps the coordinator performed.
         */
        public List<String> invokeWithRounds(List<Method> methods, int rounds) throws Exception {
            loopProbe.setRounds(rounds);
            try {
                invoke(methods);
                return new ArrayList<>(List.of("LoopProbe.steps = " + loopProbe.getSteps()));
            } finally {
                loopProbe.setRounds(0);
            }
        }

        /**
         * Test action for the case that verifies parallel storage diffs. The check itself runs in
         * {@link BarrierStorage#getDiff()}: every storage waits at the barrier, so a sequential
         * diff times out.
         *
         * @return constant result expected by the test case
         */
        @SuppressWarnings({"unused", "SameReturnValue"})
        public String parallelStorageDiff() {
            return "ok";
        }
    }

    /**
     * Storage used by {@code waitCompletion.xml} to verify that all storage diffs run in parallel.
     * A sequential diff makes the barrier time out, so the test fails.
     */
    @Getter
    @RequiredArgsConstructor
    static class BarrierStorage implements TestDataStorage {
        private final String name;
        private final CyclicBarrier barrier;

        @Override
        public List<DiffEntry> getDiff() throws Exception {
            barrier.await(5, TimeUnit.SECONDS);
            return List.of();
        }
    }

    @Data
    public static class Method {
        private final Class<?> cls;
        private final String method;
    }
}
