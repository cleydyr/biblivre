package biblivre.core.monitoring;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class FixedWindowRateLimiterTest {

    /** A clock the test moves forward by hand. */
    static final class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-11-28T10:00:00Z");

        void advanceSeconds(long seconds) {
            now = now.plusSeconds(seconds);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    @Test
    void limitsEachKeySeparately() {
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(new ManualClock());

        assertTrue(limiter.tryAcquire("a", 2));
        assertTrue(limiter.tryAcquire("a", 2));
        assertFalse(limiter.tryAcquire("a", 2));
        assertTrue(limiter.tryAcquire("b", 2));
    }

    @Test
    void resetsInTheNextMinute() {
        ManualClock clock = new ManualClock();
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(clock);

        assertTrue(limiter.tryAcquire("a", 1));
        assertFalse(limiter.tryAcquire("a", 1));

        clock.advanceSeconds(60);

        assertTrue(limiter.tryAcquire("a", 1));
    }

    @Test
    void fullTableLetsNewKeysThroughButStillLimitsTrackedOnes() {
        FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(new ManualClock(), 2);

        assertTrue(limiter.tryAcquire("spoofed-1", 1));
        assertTrue(limiter.tryAcquire("spoofed-2", 1));

        // A real client arriving after the table filled up is not locked out...
        assertTrue(limiter.tryAcquire("real-client", 1));
        assertTrue(limiter.tryAcquire("real-client", 1));

        // ...while keys counted before it filled keep their limit.
        assertFalse(limiter.tryAcquire("spoofed-1", 1));
    }
}
