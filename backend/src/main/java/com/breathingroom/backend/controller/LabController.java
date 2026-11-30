package com.breathingroom.backend.controller;

import com.breathingroom.backend.logic.LabSimulator;
import com.breathingroom.backend.service.LabService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Security lab pages (classroom demo). They answer 404 unless LAB_MODE is on, and 403 unless the request comes straight from this computer.
 * They work on a pretend resource only. See docs/SECURITY_LAB.md.
 */
@RestController
@RequestMapping("/api/lab")
public class LabController {

    private final LabService lab;

    public LabController(LabService lab) {
        this.lab = lab;
    }

    /** A pretend expensive task (default 150 ms of work, at most 500 ms) that needs one of the 4 pretend workers. */
    @GetMapping("/work")
    public ResponseEntity<Map<String, Object>> work(@RequestParam(defaultValue = "150") int ms,
                                                    @RequestHeader(value = "X-Lab-Client", required = false) String client,
                                                    HttpServletRequest request) {
        lab.requireLocalAndEnabled(request);
        return answer(lab.simulator().handle(lab.mode(), LabSimulator.cleanClient(client), ms));
    }

    /** What a normal, quick request would experience at the same time (needs a worker too, but only 20 ms of work). */
    @GetMapping("/probe")
    public ResponseEntity<Map<String, Object>> probe(@RequestHeader(value = "X-Lab-Client", required = false) String client, HttpServletRequest request) {
        lab.requireLocalAndEnabled(request);
        return answer(lab.simulator().handle(lab.mode(), LabSimulator.cleanClient(client == null ? "legit-user" : client), 20));
    }

    @GetMapping("/status")
    public Map<String, Object> status(HttpServletRequest request) {
        lab.requireLocalAndEnabled(request);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mode", lab.mode().name());
        body.put("simulation", lab.simulator().snapshot(lab.mode()));
        return body;
    }

    private static ResponseEntity<Map<String, Object>> answer(LabSimulator.Result r) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("outcome", r.outcome().name());
        body.put("latencyMs", r.latencyMs());
        return switch (r.outcome()) {
            case OK -> ResponseEntity.ok(body);
            case RATE_LIMITED -> ResponseEntity.status(429).header("Retry-After", String.valueOf(r.retryAfterSeconds())).body(body);
            case BUSY -> ResponseEntity.status(503).header("Retry-After", String.valueOf(Math.max(1, r.retryAfterSeconds()))).body(body);
        };
    }
}
