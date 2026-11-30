package com.breathingroom.backend.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    @Test
    void allowsUpToTheLimitThenBlocksWithARetryTime() {
        AtomicLong now = new AtomicLong(1_000);
        RateLimiter r = new RateLimiter(3, 10_000, 100, now::get);
        assertTrue(r.tryAcquire("a").allowed());
        assertTrue(r.tryAcquire("a").allowed());
        RateLimiter.Decision third = r.tryAcquire("a");
        assertTrue(third.allowed());
        assertEquals(0, third.remaining());
        now.set(4_000);
        RateLimiter.Decision blocked = r.tryAcquire("a");
        assertFalse(blocked.allowed());
        assertEquals(7, blocked.retryAfterSeconds());
    }

    @Test
    void windowResetsAndKeysAreIndependent() {
        AtomicLong now = new AtomicLong(0);
        RateLimiter r = new RateLimiter(1, 1_000, 100, now::get);
        assertTrue(r.tryAcquire("a").allowed());
        assertFalse(r.tryAcquire("a").allowed());
        assertTrue(r.tryAcquire("b").allowed(), "another client is not affected");
        now.set(1_000);
        assertTrue(r.tryAcquire("a").allowed(), "a new window starts");
    }

    @Test
    void memoryStaysBoundedWhenManyKeysArrive() {
        AtomicLong now = new AtomicLong(0);
        RateLimiter r = new RateLimiter(5, 60_000, 50, now::get);
        for (int i = 0; i < 5_000; i++) r.tryAcquire("k" + i);
        assertTrue(r.tryAcquire("fresh").allowed());
    }
}
