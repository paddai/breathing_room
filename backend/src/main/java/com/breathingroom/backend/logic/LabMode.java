package com.breathingroom.backend.logic;

import java.util.Locale;

/** Security lab: a local-only classroom demo of how too many requests hurt availability, and how rate limiting helps. OFF unless chosen. */
public enum LabMode {
    OFF, VULNERABLE, PROTECTED;

    /** Anything unknown or blank means OFF, so a typo can never switch the lab on. */
    public static LabMode parse(String text) {
        if (text == null) return OFF;
        return switch (text.trim().toLowerCase(Locale.ROOT)) {
            case "vulnerable" -> VULNERABLE;
            case "protected" -> PROTECTED;
            default -> OFF;
        };
    }
}
