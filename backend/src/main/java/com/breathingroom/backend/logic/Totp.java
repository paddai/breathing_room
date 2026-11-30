package com.breathingroom.backend.logic;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Time-based one-time passwords (RFC 6238, the standard behind Google Authenticator, Microsoft Authenticator, Authy and 1Password).
 * 6 digits, 30-second steps, HMAC-SHA1 (the setting every authenticator app supports). JDK only, so it is easy to test.
 * Replay protection: a code is accepted only for a time step LATER than the last one already used.
 */
public final class Totp {

    public static final int DIGITS = 6;
    public static final int PERIOD_SECONDS = 30;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Totp() {}

    /** A fresh 160-bit secret (the size the RFC recommends). */
    public static byte[] newSecret() {
        byte[] s = new byte[20];
        RANDOM.nextBytes(s);
        return s;
    }

    public static long stepAt(long epochSeconds) {
        return epochSeconds / PERIOD_SECONDS;
    }

    public static String code(byte[] secret, long step) {
        try {
            byte[] counter = new byte[8];
            long v = step;
            for (int i = 7; i >= 0; i--) {
                counter[i] = (byte) (v & 0xFF);
                v >>= 8;
            }
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] h = mac.doFinal(counter);
            int offset = h[h.length - 1] & 0x0F;
            int binary = ((h[offset] & 0x7F) << 24) | ((h[offset + 1] & 0xFF) << 16) | ((h[offset + 2] & 0xFF) << 8) | (h[offset + 3] & 0xFF);
            int otp = binary % 1_000_000;
            return String.format("%06d", otp);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 is not available", e);
        }
    }

    /** Keeps only the digits, so "123 456" and "123-456" work. Returns "" if it is not exactly 6 digits. */
    public static String cleanCode(String input) {
        if (input == null) return "";
        String digits = input.replaceAll("[\\s-]", "");
        return digits.matches("\\d{6}") ? digits : "";
    }

    /**
     * @param window how many 30-second steps either side of "now" are accepted (1 allows for small clock differences)
     * @param lastUsedStep the newest step already accepted for this user (use -1 if none), so a code cannot be used twice
     * @return the matching step, or -1 if the code is wrong or was already used
     */
    public static long verify(byte[] secret, String input, long nowEpochSeconds, int window, long lastUsedStep) {
        String given = cleanCode(input);
        if (given.isEmpty()) return -1;
        long current = stepAt(nowEpochSeconds);
        long match = -1;
        for (long s = current - window; s <= current + window; s++) {
            if (s < 0) continue;
            boolean same = MessageDigest.isEqual(code(secret, s).getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
            if (same && s > lastUsedStep) match = s; // keep looping so timing does not reveal which step matched
        }
        return match;
    }

    /** The otpauth:// link that authenticator apps understand. It contains the secret, so it must never be logged. */
    public static String otpauthUri(String issuer, String account, String secretBase32) {
        String label = enc(issuer) + ":" + enc(account);
        return "otpauth://totp/" + label + "?secret=" + secretBase32 + "&issuer=" + enc(issuer) + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + PERIOD_SECONDS;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
