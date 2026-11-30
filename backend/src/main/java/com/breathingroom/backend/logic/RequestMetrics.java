package com.breathingroom.backend.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** Counts requests for the admin dashboard: totals since start and one bucket per minute for the last 15 minutes. In memory, thread-safe. */
public final class RequestMetrics {

    public record Minute(long minuteStartEpochSeconds, long requests, long clientErrors, long serverErrors, long rateLimited) {}

    public record Snapshot(long total, long clientErrors, long serverErrors, long rateLimited, double avgMillis, List<Minute> lastMinutes) {}

    private static final int MINUTES = 15;

    private final LongSupplier nowMillis;
    private final long[] minuteId = new long[MINUTES];
    private final long[][] counts = new long[MINUTES][4]; // requests, 4xx (not 429), 5xx, 429
    private long total, client, server, limited;
    private double millisSum;

    public RequestMetrics(LongSupplier nowMillis) {
        this.nowMillis = nowMillis;
    }

    public synchronized void record(int status, long millis) {
        long minute = nowMillis.getAsLong() / 60_000L;
        int slot = (int) (minute % MINUTES);
        if (minuteId[slot] != minute) {
            minuteId[slot] = minute;
            counts[slot] = new long[4];
        }
        counts[slot][0]++;
        total++;
        millisSum += millis;
        if (status == 429) {
            limited++;
            counts[slot][3]++;
        } else if (status >= 400 && status < 500) {
            client++;
            counts[slot][1]++;
        } else if (status >= 500) {
            server++;
            counts[slot][2]++;
        }
    }

    public synchronized Snapshot snapshot() {
        long now = nowMillis.getAsLong() / 60_000L;
        List<Minute> list = new ArrayList<>();
        for (long m = now - MINUTES + 1; m <= now; m++) {
            int slot = (int) (((m % MINUTES) + MINUTES) % MINUTES);
            long[] c = minuteId[slot] == m ? counts[slot] : new long[4];
            list.add(new Minute(m * 60, c[0], c[1], c[2], c[3]));
        }
        return new Snapshot(total, client, server, limited, total == 0 ? 0 : Math.round(millisSum / total * 10) / 10.0, list);
    }
}
