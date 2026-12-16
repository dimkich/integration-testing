package io.github.dimkich.integration.testing.date.time;

import io.github.dimkich.integration.testing.NowSetter;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Service for controlling the current date-time value used in tests.
 * <p>
 * The service keeps an internal {@link ZonedDateTime} value and propagates it
 * to all configured {@link NowSetter} instances, which are responsible for
 * updating the underlying date/time providers (e.g. {@code Clock}, static helpers, etc.).
 */
@Slf4j
@RequiredArgsConstructor
public class DateTimeService {

    /** Number of full setter passes attempted before a failure is propagated. */
    private static final int MAX_ATTEMPTS = 3;

    /**
     * Registered {@link NowSetter} instances which will be updated whenever the current
     * date-time changes.
     */
    private final List<NowSetter> nowSetters;

    /**
     * Current date-time value managed by this service.
     */
    @Getter
    private ZonedDateTime dateTime;

    /**
     * Sets the current date-time.
     * <p>
     * A value equal to the already applied one is a no-op, so repeated initialization with
     * the same date-time does not invoke the setters again. Otherwise, the new value is
     * propagated to all {@link NowSetter} instances and stored internally after the pass
     * succeeds. All setters are invoked on every pass; if at least one of them fails, the
     * full pass is retried up to {@value #MAX_ATTEMPTS} times so that transient failures
     * (for example, a Redis replication hiccup) do not leave the time sources out of sync.
     * The last failure is thrown when all attempts fail.
     *
     * @param dateTime new current date-time value; must not be {@code null}
     */
    public void setNow(ZonedDateTime dateTime) {
        if (Objects.equals(this.dateTime, dateTime)) {
            return;
        }
        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            lastError = null;
            for (NowSetter setter : nowSetters) {
                try {
                    setter.setNow(dateTime);
                } catch (RuntimeException e) {
                    if (lastError == null) {
                        lastError = e;
                    } else {
                        lastError.addSuppressed(e);
                    }
                }
            }
            if (lastError == null) {
                this.dateTime = dateTime;
                return;
            }
            log.warn("Applying date-time {} attempt {}/{} failed, retrying", dateTime, attempt, MAX_ATTEMPTS, lastError);
        }
        throw lastError;
    }
}
