package biblivre.core.monitoring;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-key counter that resets every minute. Good enough to stop one noisy browser from flooding the
 * tunnel; not a precise limiter.
 *
 * <p>Memory is bounded: once {@code maxTrackedKeys} keys are counted in a window, new keys are let
 * through untracked instead of rejected. Otherwise anyone able to send many distinct keys (spoofed
 * IPs) could lock every new client out; callers keep a global limit for that case.
 */
public class FixedWindowRateLimiter {

    static final int DEFAULT_MAX_TRACKED_KEYS = 10_000;

    private static final long WINDOW_MILLIS = 60_000;

    private final Clock clock;
    private final int maxTrackedKeys;
    private final Map<String, AtomicInteger> counters = new ConcurrentHashMap<>();
    private volatile long windowStart;

    public FixedWindowRateLimiter(Clock clock) {
        this(clock, DEFAULT_MAX_TRACKED_KEYS);
    }

    FixedWindowRateLimiter(Clock clock, int maxTrackedKeys) {
        this.clock = clock;
        this.maxTrackedKeys = maxTrackedKeys;
        this.windowStart = currentWindow();
    }

    public boolean tryAcquire(String key, int limitPerMinute) {
        rollWindow();

        if (counters.size() >= maxTrackedKeys && !counters.containsKey(key)) {
            return true;
        }

        return counters.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet()
                <= limitPerMinute;
    }

    private void rollWindow() {
        long window = currentWindow();

        if (window != windowStart) {
            synchronized (this) {
                if (window != windowStart) {
                    counters.clear();
                    windowStart = window;
                }
            }
        }
    }

    private long currentWindow() {
        return clock.millis() / WINDOW_MILLIS;
    }
}
