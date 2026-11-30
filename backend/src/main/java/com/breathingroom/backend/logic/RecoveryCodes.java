package com.breathingroom.backend.logic;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One-time recovery codes for someone who loses their phone. Shown once; only BCrypt hashes are stored. */
public final class RecoveryCodes {

    // No 0/O/1/I/L so a code is easy to read from paper.
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private RecoveryCodes() {}

    /** Codes look like "K7M2P-9XQ4T". */
    public static List<String> generate(int count) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < 10; j++) {
                if (j == 5) sb.append('-');
                sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
            out.add(sb.toString());
        }
        return out;
    }

    /** What gets hashed and compared: upper case letters and digits only. "" if it cannot be a recovery code. */
    public static String normalize(String input) {
        if (input == null) return "";
        String clean = input.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        return clean.length() == 10 ? clean : "";
    }

    public static boolean looksLikeRecoveryCode(String input) {
        return !normalize(input).isEmpty();
    }
}
