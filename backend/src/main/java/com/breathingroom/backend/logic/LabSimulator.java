package com.breathingroom.backend.logic;

import javax.xml.transform.Result;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A tiny pretend "expensive endpoint" with limited capacity (like a report that can only run a few at a time).
 * It exists only for the local security lab. It never touches real data and cannot slow down the rest of the app.
 *
 *  VULNERABLE: every request is accepted and waits for a free slot, so a flood makes everyone wait or time out.
 *  PROTECTED:  a per-client rate limit and a short queue reject the flood immediately, so other clients stay fast.
 */
public final class LabSimulator {

    public enum Outcome { OK, RATE_LIMITED, BUSY }

    public record Result(Outcome outcome, long latencyMs, long retryAfterSeconds) {}

    public record ClientStats(String client, long total, long ok, long rateLimited, long busy, double avgMs, long p95Ms) {}

    public record Snapshot(String mode, int capacity, int inFlight, int waiting, long total, long ok, long rateLimited, long busy,
                           List<ClientStats> clients) {}

    private static final class Stats {
        long total, ok, rateLimited, busy;
        final long[] ring = new long[300];
        int filled, next;
        long latencySum;

        void add(Outcome o, long ms) {
            total++;
            switch (o) {
                case OK -> ok++;
                case RATE_LIMITED -> rateLimited++;
                case BUSY -> busy++;
            }
            ring[next] = ms;
            next = (next + 1) % ring.length;
            filled = Math.min(filled + 1, ring.length);
            latencySum += ms;
        }

        long p95() {
            if (filled == 0) return 0;
            long[] copy = java.util.Arrays.copyOf(ring, filled);
            java.util.Arrays.sort(copy);
            return copy[(int) Math.min(copy.length - 1, Math.ceil(copy.length * 0.95) - 1)];
        }
    }

    public static final int MAX_CLIENTS = 20;

    private final Semaphore slots;
    private final int capacity;
    private final long maxWaitMs;
    private final int maxQueueWhenProtected;
    private final RateLimiter protectedLimiter;
    private final Map<String, Stats> stats = new LinkedHashMap<>();
    private final AtomicLong requests = new AtomicLong();

    public LabSimulator(int capacity, long maxWaitMs, int maxQueueWhenProtected, RateLimiter protectedLimiter) {
        this.capacity = capacity;
        this.slots = new Semaphore(capacity, true);
        this.maxWaitMs = maxWaitMs;
        this.maxQueueWhenProtected = maxQueueWhenProtected;
        this.protectedLimiter = protectedLimiter;
    }

    /** Client names come from a header, so keep them short and plain. */
    public static String cleanClient(String raw) {
        if (raw == null || raw.isBlank()) return "default";
        String c = raw.trim().replaceAll("[^A-Za-z0-9_.-]", "");
        return c.isEmpty() ? "default" : c.substring(0, Math.min(24, c.length()));
    }

    public Result handle(LabMode mode, String client, int workMs) {
        long start = System.nanoTime();
        requests.incrementAndGet();
        int work = Math.max(0, Math.min(500, workMs));

        if (mode == LabMode.PROTECTED) {
            RateLimiter.Decision d = protectedLimiter.tryAcquire(client);
            if (!d.allowed()) return record(client, Outcome.RATE_LIMITED, start, d.retryAfterSeconds());
            if (slots.getQueueLength() >= maxQueueWhenProtected) return record(client, Outcome.BUSY, start, 1);
        }
        boolean got = false;
        try {
            got = slots.tryAcquire(maxWaitMs, TimeUnit.MILLISECONDS);
            if (!got) return record(client, Outcome.BUSY, start, 1);
            Thread.sleep(work);
            return record(client, Outcome.OK, start, 0);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return record(client, Outcome.BUSY, start, 1);
        } finally {
            if (got) slots.release();
        }
    }

    private Result record(String client, Outcome outcome, long startNanos, long retryAfter) {
        long ms = (System.nanoTime() - startNanos) / 1_000_000;
        synchronized (stats) {
            if (!stats.containsKey(client) && stats.size() >= MAX_CLIENTS) {
                return new Result(outcome, ms, retryAfter); // too many pretend clients: still answer, just do not track more
            }
            stats.computeIfAbsent(client, k -> new Stats()).add(outcome, ms);
        }
        return new Result(outcome, ms, retryAfter);
    }

    public Snapshot snapshot(LabMode mode) {
        List<ClientStats> list = new ArrayList<>();
        long total = 0, ok = 0, rl = 0, busy = 0;
        synchronized (stats) {
            for (Map.Entry<String, Stats> e : stats.entrySet()) {
                Stats s = e.getValue();
                total += s.total;
                ok += s.ok;
                rl += s.rateLimited;
                busy += s.busy;
                double avg = s.total == 0 ? 0 : (double) s.latencySum / s.total;
                list.add(new ClientStats(e.getKey(), s.total, s.ok, s.rateLimited, s.busy, Math.round(avg * 10) / 10.0, s.p95()));
            }
        }
        Collections.sort(list, (a, b) -> Long.compare(b.total(), a.total()));
        return new Snapshot(mode.name(), capacity, capacity - slots.availablePermits(), slots.getQueueLength(), total, ok, rl, busy, list);
    }

    public void reset() {
        synchronized (stats) {
            stats.clear();
        }
        protectedLimiter.clear();
    }
}
