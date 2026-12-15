package io.github.dimkich.integration.testing.date.time;

import io.github.dimkich.integration.testing.date.time.probe.TimePrefixProbe;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MockJavaTime({"io.github.dimkich.integration.testing.date.time.probe"})
@SpringBootTest(classes = MockJavaTimePrefixTest.Config.class)
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class MockJavaTimePrefixTest {
    private static final Class<?> PREFIX_PROBE = TimePrefixProbe.class;
    private final DateTimeService dateTimeService;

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

    @Configuration
    static class Config {
    }
}
