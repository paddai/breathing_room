package com.breathingroom.backend.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TokenTypesTest {

    private static final byte[] SECRET = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-11-22T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void aSignInStepTokenIsNeverAcceptedAsALoginToken() {
        TokenService t = new TokenService(SECRET, Duration.ofHours(8), NOW);
        String mfa = t.issueChallenge(5L, TokenService.MFA, Duration.ofMinutes(5));
        assertTrue(t.verify(mfa).isEmpty(), "password-only proof must not open the app");
        assertEquals(Optional.of(5L), t.verifyTyped(mfa, TokenService.MFA));
        assertTrue(t.verifyTyped(mfa, TokenService.MFA_SETUP).isEmpty(), "types are not interchangeable");
    }

    @Test
    void loginTokensStillWorkAndCannotBeUsedAsChallenges() {
        TokenService t = new TokenService(SECRET, Duration.ofHours(8), NOW);
        String access = t.issue(9L);
        assertEquals(Optional.of(9L), t.verify(access));
        assertTrue(t.verifyTyped(access, TokenService.MFA).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> t.issueChallenge(9L, TokenService.ACCESS, Duration.ofMinutes(5)));
    }

    @Test
    void challengeTokensExpireQuickly() {
        String mfa = new TokenService(SECRET, Duration.ofHours(8), NOW).issueChallenge(5L, TokenService.MFA, Duration.ofMinutes(5));
        Clock later = Clock.fixed(Instant.parse("2026-11-22T12:06:00Z"), ZoneOffset.UTC);
        assertTrue(new TokenService(SECRET, Duration.ofHours(8), later).verifyTyped(mfa, TokenService.MFA).isEmpty());
    }

    @Test
    void roleHelper() {
        assertTrue(Roles.isAdmin(Roles.ADMIN));
        assertFalse(Roles.isAdmin(Roles.CUSTOMER));
        assertFalse(Roles.isAdmin(null));
    }
}
