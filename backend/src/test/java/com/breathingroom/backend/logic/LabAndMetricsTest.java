package com.breathingroom.backend.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class LabAndMetricsTest {

    @Test
    void unknownOrBlankModeMeansOff() {
        assertEquals(LabMode.OFF, LabMode.parse(null));
        assertEquals(LabMode.OFF, LabMode.parse(""));
        assertEquals(LabMode.OFF, LabMode.parse("true"));
        assertEquals(LabMode.OFF, LabMode.parse("vulnarable"));
        assertEquals(LabMode.VULNERABLE, LabMode.parse(" Vulnerable "));
        assertEquals(LabMode.PROTECTED, LabMode.parse("PROTECTED"));
    }

    @Test
    void labRefusesToStartInProductionLikeSettings() {
        assertTrue(LabPolicy.startupProblem(LabMode.OFF, new String[]{"prod"}, "production", "0.0.0.0").isEmpty(), "off is always fine");
        assertTrue(LabPolicy.startupProblem(LabMode.VULNERABLE, new String[]{"dev"}, "development", null).isEmpty());
        assertTrue(LabPolicy.startupProblem(LabMode.VULNERABLE, new String[]{"prod"}, "development", null).isPresent());
        assertTrue(LabPolicy.startupProblem(LabMode.PROTECTED, new String[]{}, "Production", null).isPresent());
        assertTrue(LabPolicy.startupProblem(LabMode.VULNERABLE, null, "development", "0.0.0.0").isPresent());
        assertTrue(LabPolicy.startupProblem(LabMode.VULNERABLE, null, "development", "10.0.0.5").isPresent());
        assertTrue(LabPolicy.startupProblem(LabMode.VULNERABLE, null, "development", "127.0.0.1").isEmpty());
        assertTrue(LabPolicy.startupProblem(LabMode.VULNERABLE, null, "development", "localhost").isEmpty());
    }

    @Test
    void onlyDirectLocalRequestsAreAnswered() {
        assertTrue(LabPolicy.isLocalRequest("127.0.0.1", null));
        assertTrue(LabPolicy.isLocalRequest("0:0:0:0:0:0:0:1", ""));
        assertFalse(LabPolicy.isLocalRequest("203.0.113.9", null));
        assertFalse(LabPolicy.isLocalRequest("127.0.0.1", "203.0.113.9"), "a proxy header means it came from outside");
        assertFalse(LabPolicy.isLocalRequest(null, null));
    }

    @Test
    void cleanClientNamesAreShortAndPlain() {
        assertEquals("default", LabSimulator.cleanClient(null));
        assertEquals("default", LabSimulator.cleanClient("  "));
        assertEquals("attacker", LabSimulator.cleanClient("attacker"));
        assertEquals("abc", LabSimulator.cleanClient("a<b>c"));
        assertEquals(24, LabSimulator.cleanClient("x".repeat(100)).length());
    }

    private static List<LabSimulator.Result> flood(LabSimulator sim, LabMode mode, int threads, String client, int work) throws Exception {
        List<LabSimulator.Result> results = java.util.Collections.synchronizedList(new ArrayList<>());
        List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> results.add(sim.handle(mode, client, work)));
            ts.add(t);
            t.start();
        }
        for (Thread t : ts) t.join();
        return results;
    }

    @Test
    void vulnerableModeLetsAFloodStarveEveryone() throws Exception {
        LabSimulator sim = new LabSimulator(2, 150, 4, new RateLimiter(5, 10_000, 100, System::currentTimeMillis));
        List<LabSimulator.Result> r = flood(sim, LabMode.VULNERABLE, 30, "attacker", 80);
        long busy = r.stream().filter(x -> x.outcome() == LabSimulator.Outcome.BUSY).count();
        long rateLimited = r.stream().filter(x -> x.outcome() == LabSimulator.Outcome.RATE_LIMITED).count();
        assertTrue(busy > 0, "some requests time out waiting for capacity");
        assertEquals(0, rateLimited, "vulnerable mode has no rate limit");
        assertEquals(30, sim.snapshot(LabMode.VULNERABLE).total());
    }

    @Test
    void protectedModeStopsTheFloodAndKeepsOtherClientsServed() throws Exception {
        LabSimulator sim = new LabSimulator(2, 400, 4, new RateLimiter(5, 10_000, 100, System::currentTimeMillis));
        List<LabSimulator.Result> r = flood(sim, LabMode.PROTECTED, 30, "attacker", 20);
        long rateLimited = r.stream().filter(x -> x.outcome() == LabSimulator.Outcome.RATE_LIMITED).count();
        assertTrue(rateLimited >= 20, "most of the flood is rejected quickly, was " + rateLimited);
        LabSimulator.Result legit = sim.handle(LabMode.PROTECTED, "legit-user", 20);
        assertEquals(LabSimulator.Outcome.OK, legit.outcome(), "a different client is still served");
        assertTrue(sim.snapshot(LabMode.PROTECTED).clients().stream().anyMatch(c -> c.client().equals("legit-user") && c.ok() == 1));
        sim.reset();
        assertEquals(0, sim.snapshot(LabMode.PROTECTED).total());
    }

    @Test
    void requestMetricsCountByMinuteAndStatus() {
        AtomicLong now = new AtomicLong(60_000L * 100);
        RequestMetrics m = new RequestMetrics(now::get);
        m.record(200, 10);
        m.record(404, 20);
        m.record(500, 30);
        m.record(429, 0);
        now.addAndGet(60_000);
        m.record(200, 10);
        RequestMetrics.Snapshot s = m.snapshot();
        assertEquals(5, s.total());
        assertEquals(1, s.clientErrors());
        assertEquals(1, s.serverErrors());
        assertEquals(1, s.rateLimited());
        assertEquals(15, s.lastMinutes().size());
        assertEquals(1, s.lastMinutes().get(14).requests());
        assertEquals(4, s.lastMinutes().get(13).requests());
        assertEquals(1, s.lastMinutes().get(13).rateLimited());
    }
}
