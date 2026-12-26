package io.github.dimkich.integration.testing;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.dimkich.integration.testing.assertion.StringAssertion;
import io.github.dimkich.integration.testing.execution.StubBean;
import io.github.dimkich.integration.testing.execution.StubCall;
import io.github.dimkich.integration.testing.execution.TestExecutionPool;
import io.github.dimkich.integration.testing.format.common.map.JsonMapAsEntries;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

@SpringBootTest(classes = IntegrationTestingTest.Config.class,
        properties = "integration.testing.stub.spy-create-data=true")
@StubBean(stubClass = IntegrationTestingTest.Converter.class)
@StubBean(name = "spyConverter", stubClass = IntegrationTestingTest.Converter.class, spy = true,
        methods = {"convertToString", "noArgs", "fail"}, cloneArgsAndResult = true)
@StubBean(name = "limitedConverter", stubClass = IntegrationTestingTest.LimitedConverter.class,
        methods = "charge")
@StubBean(name = "concurrentConverter", stubClass = IntegrationTestingTest.ConcurrentConverter.class, spy = true,
        methods = "convert")
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class IntegrationTestingTest {
    private final DynamicTestBuilder dynamicTestBuilder;

    @TestFactory
    Stream<DynamicNode> tests() {
        return dynamicTestBuilder.build("integrationTesting.xml");
    }

    @Configuration
    @Import(Converter.class)
    static class Config {
        @Bean
        TestSetupModule testModule() {
            return new TestSetupModule()
                    .addSubTypes(Amount.class, SortedBook.class, UnorderedBook.class, CauseOnlyException.class);
        }

        @Bean
        LimitedConverter limitedConverter() {
            return new LimitedConverter();
        }

        @Bean
        CauseOnlyConverter causeOnlyConverter() {
            return new CauseOnlyConverter();
        }

        @Bean
        Converter spyConverter() {
            return new Converter();
        }

        @Bean
        ArgChangeCaller argChangeCaller(@Qualifier("converter") Converter converter) {
            return new ArgChangeCaller(converter);
        }

        @Bean
        ConcurrentConverter concurrentConverter() {
            return new ConcurrentConverter();
        }

        @Bean
        ConcurrentProbe concurrentProbe(ConcurrentConverter concurrentConverter) {
            return new ConcurrentProbe(concurrentConverter);
        }

        @Bean
        PoolProbe poolProbe() {
            return new PoolProbe();
        }

        @Bean
        @Primary
        Assertion assertion(StringAssertion stringAssertion) {
            return new Assertion() {
                @Override
                public void setExpected(Test expected) throws Exception {
                    stringAssertion.setExpected(expected);
                }

                @Override
                public void assertTestsEquals(Test actual) throws Exception {
                    if ("convertTwice".equals(actual.getMethod())) {
                        Assertions.assertEquals("real 1,real 1", actual.getResult());
                        List<StubCall> stubCalls = actual.getStubCall();
                        Assertions.assertEquals(1, stubCalls.size());
                        StubCall stubCall = stubCalls.get(0);
                        Assertions.assertEquals("spyConverter", stubCall.getName());
                        Assertions.assertEquals("convertToString", stubCall.getMethod());
                        Assertions.assertEquals(List.of(1), stubCall.getArgs());
                        Assertions.assertEquals(List.of("real 1"), stubCall.getResult());
                        return;
                    }
                    if ("concurrentCalls".equals(actual.getMethod())) {
                        Assertions.assertEquals("ok", actual.getResult());
                        List<StubCall> stubCalls = actual.getStubCall();
                        Assertions.assertEquals(4, stubCalls.size());
                        Map<Integer, String> results = new TreeMap<>();
                        for (StubCall stubCall : stubCalls) {
                            Assertions.assertEquals("concurrentConverter", stubCall.getName());
                            Assertions.assertEquals("convert", stubCall.getMethod());
                            Assertions.assertEquals(1, stubCall.getArgs().size());
                            results.put((Integer) stubCall.getArgs().get(0), (String) stubCall.getResult().get(0));
                        }
                        Assertions.assertEquals(Map.of(1, "real 1", 2, "real 2", 3, "real 3", 4, "real 4"), results);
                        return;
                    }
                    if ("noArgs".equals(actual.getMethod()) && "spyConverter".equals(actual.getBean())) {
                        Assertions.assertEquals("real no args", actual.getResult());
                        List<StubCall> stubCalls = actual.getStubCall();
                        Assertions.assertEquals(1, stubCalls.size());
                        StubCall stubCall = stubCalls.get(0);
                        Assertions.assertEquals("spyConverter", stubCall.getName());
                        Assertions.assertEquals("noArgs", stubCall.getMethod());
                        Assertions.assertNull(stubCall.getArgs());
                        Assertions.assertEquals(List.of("real no args"), stubCall.getResult());
                        return;
                    }
                    stringAssertion.assertTestsEquals(actual);
                }

                @Override
                public void afterTests(Test rootTest) {
                }
            };
        }
    }

    public static class CauseOnlyConverter {
        public String fail(String message) throws CauseOnlyException {
            throw new CauseOnlyException(new MessageThrowable(message));
        }
    }

    public static class CauseOnlyException extends Exception {
        private static final long serialVersionUID = 1L;

        public CauseOnlyException(Throwable cause) {
            super(cause);
        }
    }

    private static final class MessageThrowable extends Throwable {
        private static final long serialVersionUID = 1L;

        private MessageThrowable(String message) {
            super(message);
        }

        @Override
        public String toString() {
            return getMessage();
        }
    }

    public static class LimitedConverter {
        public String charge(String value) {
            return "real " + value;
        }

        public String convertToString(Integer value) {
            return "real " + value;
        }
    }

    @Component("converter")
    public static class Converter {
        private static final String NO_ARGS_RESULT = "real no args";

        public String convertToString(Integer integer) {
            return "real " + integer;
        }

        public String convertTwice(Integer integer) {
            return convertToString(integer) + "," + convertToString(integer);
        }

        public String noArgs() {
            return NO_ARGS_RESULT;
        }

        public String charge(BigDecimal amount) {
            return "real " + amount;
        }

        public String amount(Amount amount) {
            return "real " + amount;
        }

        public String sorted(SortedBook book) {
            return "real " + book;
        }

        public String unordered(UnorderedBook book) {
            return "real " + book;
        }

        public String fail(String message) {
            throw new IllegalStateException("real " + message);
        }

        public String combine(String prefix, Integer value, String suffix) {
            return "real " + prefix + value + suffix;
        }

        public String changeBytes(byte[] data) {
            return "real " + Arrays.toString(data);
        }

        public String changeList(List<Object> data) {
            return "real " + data;
        }

        public String changeSet(Set<Object> data) {
            return "real " + data;
        }

        public String changeMap(Map<Object, Object> data) {
            return "real " + data;
        }

        public String changePair(List<Object> first, List<Object> second) {
            return "real " + first + "/" + second;
        }

        public void fillList(List<Object> data) {
            throw new UnsupportedOperationException("real fillList must not be called in tests");
        }
    }

    public static class ConcurrentConverter {
        private CountDownLatch entered;
        private CountDownLatch release;

        public void arm(CountDownLatch entered, CountDownLatch release) {
            this.entered = entered;
            this.release = release;
        }

        public String convert(Integer value) throws InterruptedException {
            if (Integer.valueOf(1).equals(value)) {
                entered.countDown();
                if (!release.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("concurrent probe release timeout");
                }
            }
            return "real " + value;
        }
    }

    @RequiredArgsConstructor
    public static class ConcurrentProbe {
        private final ConcurrentConverter concurrentConverter;

        @SuppressWarnings("SameReturnValue")
        public String concurrentCalls() throws Exception {
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            concurrentConverter.arm(entered, release);
            ExecutorService executor = Executors.newFixedThreadPool(4);
            try {
                Future<String> first = executor.submit(() -> concurrentConverter.convert(1));
                Assertions.assertTrue(entered.await(5, TimeUnit.SECONDS));
                List<Future<String>> others = new ArrayList<>();
                for (int value = 2; value <= 4; value++) {
                    int current = value;
                    others.add(executor.submit(() -> concurrentConverter.convert(current)));
                }
                for (Future<String> other : others) {
                    other.get(5, TimeUnit.SECONDS);
                }
                release.countDown();
                first.get(5, TimeUnit.SECONDS);
                return "ok";
            } finally {
                release.countDown();
                executor.shutdownNow();
            }
        }
    }

    public static class PoolProbe {
        @SuppressWarnings("SameReturnValue")
        public String interruptedInvokeAllAwaitsTasks() throws Exception {
            CountDownLatch tasksStarted = new CountDownLatch(2);
            CountDownLatch release = new CountDownLatch(1);
            AtomicInteger finished = new AtomicInteger();
            AtomicReference<Throwable> thrown = new AtomicReference<>();
            AtomicBoolean interruptedFlag = new AtomicBoolean();
            Thread caller = new Thread(() -> {
                try {
                    TestExecutionPool.instance().invokeAll(List.of("a", "b"), item -> {
                        tasksStarted.countDown();
                        if (!release.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("pool probe release timeout");
                        }
                        finished.incrementAndGet();
                        return item;
                    });
                    thrown.set(new AssertionError("invokeAll returned without failure"));
                } catch (Throwable e) {
                    thrown.set(e);
                }
                interruptedFlag.set(Thread.currentThread().isInterrupted());
            }, "pool-probe-caller");
            caller.start();
            try {
                Assertions.assertTrue(tasksStarted.await(5, TimeUnit.SECONDS));
                caller.interrupt();
                caller.join(500);
                Assertions.assertTrue(caller.isAlive(), "invokeAll abandoned tasks after interruption");
                release.countDown();
                caller.join(5000);
                Assertions.assertFalse(caller.isAlive());
                Assertions.assertEquals(2, finished.get());
                Assertions.assertInstanceOf(InterruptedException.class, thrown.get(), String.valueOf(thrown.get()));
                Assertions.assertTrue(interruptedFlag.get(), "interrupt flag must be restored");
                return "ok";
            } finally {
                release.countDown();
                caller.interrupt();
                caller.join(5000);
            }
        }
    }

    @RequiredArgsConstructor
    public static class ArgChangeCaller {
        private final Converter converter;

        public String byteCalls(Integer count) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < count; i++) {
                byte[] buffer = {1, 2, 3, 4};
                String value = converter.changeBytes(buffer);
                append(result, i, Arrays.toString(buffer) + "|" + value);
            }
            return result.toString();
        }

        public String listCalls(Integer count) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < count; i++) {
                List<Object> list = new ArrayList<>(List.of("orig"));
                String value = converter.changeList(list);
                append(result, i, list + "|" + value);
            }
            return result.toString();
        }

        public String setCalls(Integer count) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < count; i++) {
                Set<Object> set = new LinkedHashSet<>(List.of("orig"));
                String value = converter.changeSet(set);
                append(result, i, set + "|" + value);
            }
            return result.toString();
        }

        public String mapCalls(Integer count) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < count; i++) {
                Map<Object, Object> map = new LinkedHashMap<>();
                map.put("orig", 1);
                String value = converter.changeMap(map);
                append(result, i, map + "|" + value);
            }
            return result.toString();
        }

        public String twoListCalls(Integer count) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < count; i++) {
                List<Object> first = new ArrayList<>(List.of("one"));
                List<Object> second = new ArrayList<>(List.of("two"));
                String value = converter.changePair(first, second);
                append(result, i, first + "/" + second + "|" + value);
            }
            return result.toString();
        }

        public String voidCalls(Integer count) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < count; i++) {
                List<Object> list = new ArrayList<>(List.of("orig"));
                converter.fillList(list);
                append(result, i, list.toString());
            }
            return result.toString();
        }

        public String listCallsAfterFailure() {
            List<Object> list = new ArrayList<>(List.of("orig"));
            try {
                converter.changeList(list);
                return "no exception|" + list;
            } catch (IllegalStateException e) {
                return e.getMessage() + "|" + list;
            }
        }

        public String listCallsWithNull() {
            return converter.changeList(null);
        }

        public String immutableList() {
            List<Object> list = List.of("orig");
            return immutableResult(() -> converter.changeList(list), list);
        }

        public String immutableSet() {
            Set<Object> set = Set.of("orig");
            return immutableResult(() -> converter.changeSet(set), set);
        }

        public String immutableMap() {
            Map<Object, Object> map = Map.of("orig", 1);
            return immutableResult(() -> converter.changeMap(map), map);
        }

        private String immutableResult(Runnable action, Object value) {
            try {
                action.run();
                return "no error|" + value;
            } catch (IllegalStateException e) {
                return "ISE|" + value + "|" + e.getMessage().contains("argChange index 0");
            }
        }

        private void append(StringBuilder result, int index, String value) {
            if (index > 0) {
                result.append(";");
            }
            result.append(value);
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Amount {
        private BigDecimal value;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SortedBook {
        @JsonProperty("bid")
        @JsonMapAsEntries(entryFormat = JsonMapAsEntries.EntryFormat.KEY_AS_ATTRIBUTE)
        private TreeMap<BigDecimal, BigDecimal> bids;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnorderedBook {
        @JsonProperty("entry")
        @JsonMapAsEntries(entryFormat = JsonMapAsEntries.EntryFormat.KEY_AS_ATTRIBUTE)
        private LinkedHashMap<BigDecimal, String> entries;
    }
}
