package io.github.dimkich.integration.testing.date.time;

import io.github.dimkich.integration.testing.NowSetter;
import io.github.dimkich.integration.testing.date.time.probe.TimePrefixProbe;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MockJavaTime({"io.github.dimkich.integration.testing.date.time.probe"})
@SpringBootTest(classes = MockJavaTimePrefixTest.Config.class)
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class MockJavaTimePrefixTest {
    private static final Class<?> PREFIX_PROBE = TimePrefixProbe.class;
    private final DateTimeService dateTimeService;
    private final CountingNowSetter countingNowSetter;

    @Test
    void packagePrefixMocksCurrentTimeMillis() {
        ZonedDateTime expectedTime = ZonedDateTime.of(2020, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC);
        dateTimeService.setNow(expectedTime);
        long expected = expectedTime.toInstant().toEpochMilli();
        assertSame(TimePrefixProbe.class, PREFIX_PROBE);
        StubAnswer.enable(() -> {
            TimePrefixProbe probe = new TimePrefixProbe();
            assertEquals(expected, probe.now());
            return null;
        });
        assertTrue(Math.abs(System.currentTimeMillis() - expected) > 86_400_000L);
    }

    @Test
    void jdkTimeClassesUseConfiguredTime() {
        ZonedDateTime expectedTime = ZonedDateTime.of(2020, 1, 2, 3, 4, 5, 0, ZoneOffset.ofHours(3));
        dateTimeService.setNow(expectedTime);

        StubAnswer.enable(() -> {
            assertEquals(expectedTime.toInstant(), new Date().toInstant());
            assertEquals(expectedTime.toInstant(), Clock.systemUTC().instant());
            assertEquals(expectedTime.getOffset().getTotalSeconds() * 1000, TimeZone.getDefault().getRawOffset());
        });
    }

    @Test
    void repeatedSetNowWithSameValueInvokesSettersOnce() {
        ZonedDateTime initial = ZonedDateTime.of(2023, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC);
        ZonedDateTime changed = initial.plusDays(1);
        countingNowSetter.reset();

        dateTimeService.setNow(initial);
        dateTimeService.setNow(initial);

        assertEquals(1, countingNowSetter.getCalls());
        dateTimeService.setNow(changed);
        assertEquals(2, countingNowSetter.getCalls());
    }

    @Configuration
    static class Config {
        @Bean
        CountingNowSetter countingNowSetter() {
            return new CountingNowSetter();
        }
    }

    static class CountingNowSetter implements NowSetter {
        private final AtomicInteger calls = new AtomicInteger();

        @Override
        public void setNow(ZonedDateTime dateTime) {
            calls.incrementAndGet();
        }

        int getCalls() {
            return calls.get();
        }

        void reset() {
            calls.set(0);
        }
    }
}
