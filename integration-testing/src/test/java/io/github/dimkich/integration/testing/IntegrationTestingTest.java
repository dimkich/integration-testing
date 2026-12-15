package io.github.dimkich.integration.testing;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.dimkich.integration.testing.execution.StubBean;
import io.github.dimkich.integration.testing.format.common.map.JsonMapAsEntries;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.TreeMap;
import java.util.stream.Stream;

@SpringBootTest(classes = IntegrationTestingTest.Config.class)
@StubBean(stubClass = IntegrationTestingTest.Converter.class)
@StubBean(name = "spyConverter", stubClass = IntegrationTestingTest.Converter.class, spy = true,
        cloneArgsAndResult = true)
@StubBean(name = "limitedConverter", stubClass = IntegrationTestingTest.LimitedConverter.class,
        methods = "charge")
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
            return new TestSetupModule().addSubTypes(Amount.class, SortedBook.class, UnorderedBook.class);
        }

        @Bean
        LimitedConverter limitedConverter() {
            return new LimitedConverter();
        }

        @Bean
        Converter spyConverter() {
            return new Converter();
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
