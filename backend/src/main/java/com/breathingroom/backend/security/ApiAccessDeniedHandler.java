package com.breathingroom.backend.security;

import com.breathingroom.backend.logic.EventTypes;
import com.breathingroom.backend.logic.SecurityMessages;
import com.breathingroom.backend.service.SecurityEventService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;

/** A signed-in person tried a page their role may not open (for example a customer opening /api/admin). Answer 403 in plain words and log it. */
public class ApiAccessDeniedHandler implements AccessDeniedHandler {

    private final SecurityEventService events;

    public ApiAccessDeniedHandler(SecurityEventService events) {
        this.events = events;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e) throws IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Long userId = auth != null && auth.getPrincipal() instanceof Long id ? id : null;
        String path = request.getRequestURI();
        events.record(EventTypes.ACCESS_DENIED, userId, null, ClientIp.of(request),
                "Blocked from " + (path.length() > 120 ? path.substring(0, 120) : path));
        response.setStatus(403);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"" + SecurityMessages.FORBIDDEN + "\"}");
    }
}
