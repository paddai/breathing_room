package com.breathingroom.backend.logic;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Issues and checks signed login tokens (standard HS256 JWT format: header.payload.signature).
 * Uses only the JDK, so it is easy to test. Security rules built in:
 *  - the header must be exactly the HS256 header (so "alg":"none" tricks are rejected),
 *  - the signature is compared in constant time,
 *  - the signature is checked BEFORE the payload is trusted,
 *  - tokens expire.
 */
public final class TokenService {

    private static final String HEADER_JSON = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DEC = Base64.getUrlDecoder();
    private static final Pattern SUB = Pattern.compile("\"sub\":\"(\\d{1,18})\"");
    private static final Pattern EXP = Pattern.compile("\"exp\":(\\d{1,12})");
    private static final Pattern TYP = Pattern.compile("\"typ\":\"([a-z-]{1,20})\"");

    /** The token a signed-in person uses for every request. */
    public static final String ACCESS = "access";
    /** Short-lived, proves only "the password was right": the second step (the 2FA code) is still needed. */
    public static final String MFA = "mfa";
    /** Short-lived, lets an administrator finish setting up 2FA after the password step. */
    public static final String MFA_SETUP = "mfa-setup";

    private final byte[] secret;
    private final long ttlSeconds;
    private final Clock clock;

    public TokenService(byte[] secret, Duration ttl, Clock clock) {
        if (secret == null || secret.length < 32) {
            throw new IllegalArgumentException("The token secret must be at least 32 bytes long.");
        }
        this.secret = secret.clone();
        this.ttlSeconds = ttl.getSeconds();
        this.clock = clock;
    }

    public long ttlSeconds() {
        return ttlSeconds;
    }

    public String issue(long userId) {
        return issueTyped(userId, ACCESS, ttlSeconds);
    }

    /** A short-lived token for the middle of the sign-in (password done, 2FA still to do). It is NOT accepted as a login token. */
    public String issueChallenge(long userId, String type, Duration ttl) {
        if (ACCESS.equals(type)) throw new IllegalArgumentException("Use issue() for login tokens.");
        return issueTyped(userId, type, ttl.getSeconds());
    }

    private String issueTyped(long userId, String type, long ttl) {
        long now = clock.instant().getEpochSecond();
        String payload = "{\"sub\":\"" + userId + "\",\"typ\":\"" + type + "\",\"iat\":" + now + ",\"exp\":" + (now + ttl) + "}";
        String signingInput = ENC.encodeToString(HEADER_JSON.getBytes(StandardCharsets.UTF_8)) + "."
                + ENC.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return signingInput + "." + ENC.encodeToString(hmac(signingInput));
    }

    /** @return the user id if the token is a genuine, unexpired LOGIN token, otherwise empty. Challenge tokens are refused here. */
    public Optional<Long> verify(String token) {
        return verifyTyped(token, ACCESS);
    }

    /** @return the user id if the token is genuine, unexpired and of exactly this type, otherwise empty. */
    public Optional<Long> verifyTyped(String token, String expectedType) {
        try {
            if (token == null || token.length() > 2048) return Optional.empty();
            String[] parts = token.split("\\.", -1);
            if (parts.length != 3) return Optional.empty();
            if (!HEADER_JSON.equals(new String(DEC.decode(parts[0]), StandardCharsets.UTF_8))) return Optional.empty();
            byte[] expected = hmac(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expected, DEC.decode(parts[2]))) return Optional.empty();
            String payload = new String(DEC.decode(parts[1]), StandardCharsets.UTF_8);
            Matcher sub = SUB.matcher(payload);
            Matcher exp = EXP.matcher(payload);
            if (!sub.find() || !exp.find()) return Optional.empty();
            Matcher typ = TYP.matcher(payload);
            String type = typ.find() ? typ.group(1) : ACCESS; // tokens made before 2FA existed have no type and are login tokens
            if (!type.equals(expectedType)) return Optional.empty();
            if (clock.instant().getEpochSecond() >= Long.parseLong(exp.group(1))) return Optional.empty();
            return Optional.of(Long.parseLong(sub.group(1)));
        } catch (IllegalArgumentException e) { // bad base64 or number
            return Optional.empty();
        }
    }

    private byte[] hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
