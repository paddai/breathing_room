package com.breathingroom.backend.security;

import com.breathingroom.backend.logic.EventTypes;
import com.breathingroom.backend.logic.RateLimiter;
import com.breathingroom.backend.logic.SecurityMessages;
import com.breathingroom.backend.service.SecurityEventService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * First line of defence against floods and password guessing. Runs before sign-in is even checked.
 *  - sign-in, sign-up and 2FA pages get a strict limit per client address (stops guessing),
 *  - every other /api page gets a generous limit per client address (stops floods).
 * A client over the limit gets HTTP 429 with a plain message and a Retry-After header. The security lab pages are handled separately.
 * Not a @Component on purpose: it is added to the security chain only.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final boolean enabled;
    private final RateLimiter apiLimiter;
    private final RateLimiter authLimiter;
    private final RateLimiter logLimiter; // writes at most one log line per client per minute, so a flood cannot also flood the database
    private final SecurityEventService events;

    public RateLimitFilter(boolean enabled, RateLimiter apiLimiter, RateLimiter authLimiter, RateLimiter logLimiter, SecurityEventService events) {
        this.enabled = enabled;
        this.apiLimiter = apiLimiter;
        this.authLimiter = authLimiter;
        this.logLimiter = logLimiter;
        this.events = events;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !enabled || !path.startsWith("/api/") || path.startsWith("/api/lab/") || "OPTIONS".equals(request.getMethod());
    }

    private static boolean isAuthPath(String path) {
        return path.equals("/api/auth/login") || path.equals("/api/auth/register") || path.startsWith("/api/auth/2fa/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean auth = isAuthPath(path);
        String ip = ClientIp.of(request);
        RateLimiter.Decision d = (auth ? authLimiter : apiLimiter).tryAcquire(ip);
        if (d.allowed()) {
            chain.doFilter(request, response);
            return;
        }
        if (logLimiter.tryAcquire(ip + (auth ? "|auth" : "|api")).allowed()) {
            events.record(EventTypes.RATE_LIMITED, null, null, ip, auth ? "Too many sign-in requests" : "Too many requests");
        }
        String message = SecurityMessages.tooFast(d.retryAfterSeconds());
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(d.retryAfterSeconds()));
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"" + message + "\"}");
    }
}
