package com.breathingroom.backend.service;

import com.breathingroom.backend.logic.LabMode;
import com.breathingroom.backend.logic.LabPolicy;
import com.breathingroom.backend.logic.LabSimulator;
import com.breathingroom.backend.logic.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * The security lab (a classroom demo, local computer only).
 *  - It is OFF unless LAB_MODE is set to "vulnerable" or "protected" in backend/.env.
 *  - If it is on while the app looks like a real deployment (a production profile, APP_ENV=production, or a public server.address),
 *    the backend REFUSES TO START.
 *  - Lab pages answer only requests that come directly from this computer.
 *  - It works on a small pretend resource and never touches real data or other pages.
 *  - It cannot be switched on while the app runs; an administrator can only flip between "vulnerable" and "protected" if it was on at start.
 */
@Service
public class LabService {

    private static final Logger log = LoggerFactory.getLogger(LabService.class);

    private final LabMode startMode;
    private final AtomicReference<LabMode> mode;
    private final LabSimulator simulator;

    public LabService(@Value("${app.lab.mode:off}") String modeText, @Value("${app.environment:development}") String appEnvironment,
                      @Value("${server.address:}") String serverAddress, Environment env) {
        LabMode requested = LabMode.parse(modeText);
        Optional<String> problem = LabPolicy.startupProblem(requested, env.getActiveProfiles(), appEnvironment, serverAddress);
        if (problem.isPresent()) throw new IllegalStateException(problem.get());
        this.startMode = requested;
        this.mode = new AtomicReference<>(requested);
        // 4 pretend workers, a 3 second patience limit, and in protected mode a short queue and 20 requests per 10 seconds per client
        this.simulator = new LabSimulator(4, 3000, 8, new RateLimiter(20, 10_000, 200, System::currentTimeMillis));
        if (requested != LabMode.OFF) {
            log.warn("==================================================================================");
            log.warn(" SECURITY LAB MODE IS ON ({}). Local classroom demo only - never use on a public server.", requested);
            log.warn(" Lab pages answer this computer only. Set LAB_MODE=off in backend/.env to turn it off.");
            log.warn("==================================================================================");
        }
    }

    public LabMode mode() {
        return mode.get();
    }

    public boolean enabledAtStart() {
        return startMode != LabMode.OFF;
    }

    public LabSimulator simulator() {
        return simulator;
    }

    /** Lab pages pretend not to exist when the lab is off, and refuse anyone who is not on this computer. */
    public void requireLocalAndEnabled(HttpServletRequest request) {
        if (mode.get() == LabMode.OFF) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found.");
        if (!isLocal(request)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The security lab only answers requests from this computer.");
    }

    public boolean isLocal(HttpServletRequest request) {
        return LabPolicy.isLocalRequest(request.getRemoteAddr(), request.getHeader("X-Forwarded-For"));
    }

    /** Only switches between the two lab modes, and only if the lab was turned on at startup. */
    public LabMode switchMode(LabMode wanted) {
        if (!enabledAtStart()) throw new ResponseStatusException(HttpStatus.CONFLICT, "The security lab is off. Set LAB_MODE in backend/.env and restart the backend to use it.");
        if (wanted == LabMode.OFF) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose vulnerable or protected. To turn the lab off, set LAB_MODE=off and restart.");
        mode.set(wanted);
        simulator.reset();
        return wanted;
    }
}
