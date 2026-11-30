package com.breathingroom.backend.security;

import com.breathingroom.backend.logic.SecretBox;
import java.util.Optional;

/** Holds the key that encrypts 2FA secrets. If no key is configured, 2FA is "not ready" and the server fails closed for anyone who needs it. */
public class TwoFactorVault {

    private final SecretBox box; // null when no key is configured

    public TwoFactorVault(SecretBox box) {
        this.box = box;
    }

    public boolean ready() {
        return box != null;
    }

    public String seal(String plain) {
        if (box == null) throw new IllegalStateException("No 2FA encryption key");
        return box.seal(plain);
    }

    public Optional<String> open(String sealed) {
        if (box == null || sealed == null) return Optional.empty();
        return box.open(sealed);
    }
}
