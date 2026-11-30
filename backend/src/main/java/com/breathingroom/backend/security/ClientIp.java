package com.breathingroom.backend.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The address a request really came from (the network connection), as a short text.
 * Headers such as X-Forwarded-For are NOT trusted: anyone can type them, which would let an attacker dodge the rate limit.
 * If the backend is ever placed behind a trusted proxy, change this one method.
 */
public final class ClientIp {

    private ClientIp() {}

    public static String of(HttpServletRequest request) {
        String a = request.getRemoteAddr();
        return a == null ? "unknown" : (a.length() > 64 ? a.substring(0, 64) : a);
    }
}
