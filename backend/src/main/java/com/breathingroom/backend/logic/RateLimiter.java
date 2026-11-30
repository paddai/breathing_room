package com.breathingroom.backend.logic;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Allows at most `limit` requests per `windowMillis` for each key (for example one client address).
 * Fixed windows, in memory, thread-safe. Memory is capped: when there are too many keys the oldest are dropped.
 * Pure Java so it is easy to test.
 */
public final class RateLimiter {

    public record Decision(boolean allowed, long retryAfterSeconds, int remaining) {}

    private static final class Window {
        long start;
        int count;
    }

    private final int limit;
    private final long windowMillis;
    private final LongSupplier nowMillis;
    private final Map<String, Window> windows;

    public RateLimiter(int limit, long windowMillis, int maxKeys, LongSupplier nowMillis) {
        this.limit = Math.max(1, limit);
        this.windowMillis = Math.max(1, windowMillis);
        this.nowMillis = nowMillis;
        final int cap = Math.max(10, maxKeys);
        this.windows = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Window> eldest) {
                return size() > cap;
            }
        };
    }

    public int limit() {
        return limit;
    }

    public synchronized Decision tryAcquire(String key) {
        long now = nowMillis.getAsLong();
        Window w = windows.get(key);
        if (w == null || now - w.start >= windowMillis) {
            w = new Window();
            w.start = now;
            windows.put(key, w);
        }
        if (w.count >= limit) {
            long waitMs = Math.max(1, w.start + windowMillis - now);
            return new Decision(false, (waitMs + 999) / 1000, 0);
        }
        w.count++;
        return new Decision(true, 0, limit - w.count);
    }

    public synchronized void clear() {
        windows.clear();
    }
}
