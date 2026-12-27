package com.finova.security;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Allows at most {@code limit} calls per key in each time window. In-memory (single server). */
public class FixedWindowRateLimiter {

    private static final int CLEANUP_THRESHOLD = 10_000;

    private static final class Counter {
        long windowStart;
        int count;

        Counter(long windowStart) {
            this.windowStart = windowStart;
        }
    }

    private final int limit;
    private final long windowMillis;
    private final Clock clock;
    private final Map<String, Counter> counters = new ConcurrentHashMap<>();

    public FixedWindowRateLimiter(int limit, long windowMillis, Clock clock) {
        this.limit = limit;
        this.windowMillis = windowMillis;
        this.clock = clock;
    }

    /** @return true if the call is allowed, false if the key has used up its limit in this window */
    public boolean tryAcquire(String key) {
        long now = clock.millis();
        if (counters.size() > CLEANUP_THRESHOLD) {
            counters.entrySet().removeIf(e -> now - e.getValue().windowStart >= windowMillis);
        }
        Counter counter = counters.computeIfAbsent(key, k -> new Counter(now));
        synchronized (counter) {
            if (now - counter.windowStart >= windowMillis) {
                counter.windowStart = now;
                counter.count = 0;
            }
            if (counter.count >= limit) {
                return false;
            }
            counter.count++;
            return true;
        }
    }
}
