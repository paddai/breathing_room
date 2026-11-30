package com.breathingroom.backend.service;

import com.breathingroom.backend.dto.Dtos;
import com.breathingroom.backend.logic.TokenService;
import com.breathingroom.backend.model.AppUser;
import java.time.Duration;

/** Builds the answers of the sign-in endpoints in one place, so every path returns the same shape. */
final class AuthResponses {

    static final Duration MFA_TTL = Duration.ofMinutes(5);
    static final Duration SETUP_TTL = Duration.ofMinutes(15);

    private AuthResponses() {}

    static Dtos.UserDto user(AppUser u) {
        return new Dtos.UserDto(u.getId(), u.getEmail(), u.getRole(), u.isTwoFactorEnabled());
    }

    /** A finished sign-in. */
    static Dtos.AuthResponse session(AppUser u, TokenService tokens) {
        return new Dtos.AuthResponse(tokens.issue(u.getId()), tokens.ttlSeconds(), user(u), false, false, null);
    }

    /** The password was right but a code from the authenticator app is still needed. */
    static Dtos.AuthResponse needsCode(AppUser u, TokenService tokens) {
        return new Dtos.AuthResponse(null, 0, user(u), true, false, tokens.issueChallenge(u.getId(), TokenService.MFA, MFA_TTL));
    }

    /** The password was right but 2FA must be set up before sign-in can finish. */
    static Dtos.AuthResponse needsSetup(AppUser u, TokenService tokens) {
        return new Dtos.AuthResponse(null, 0, user(u), false, true, tokens.issueChallenge(u.getId(), TokenService.MFA_SETUP, SETUP_TTL));
    }
}
