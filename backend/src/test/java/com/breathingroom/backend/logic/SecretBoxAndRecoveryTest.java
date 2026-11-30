package com.breathingroom.backend.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class SecretBoxAndRecoveryTest {

    private static final String KEY = "0123456789abcdef0123456789abcdef-key";

    @Test
    void sealedSecretOpensWithTheSameKeyOnly() {
        SecretBox box = new SecretBox(KEY);
        String sealed = box.seal("JBSWY3DPEHPK3PXP");
        assertFalse(sealed.contains("JBSWY3DPEHPK3PXP"), "the secret must not be readable in the stored text");
        assertEquals("JBSWY3DPEHPK3PXP", box.open(sealed).orElseThrow());
        assertTrue(new SecretBox("another-key-another-key-another-key-1").open(sealed).isEmpty());
    }

    @Test
    void sealingTwiceGivesDifferentTextAndTamperingIsDetected() {
        SecretBox box = new SecretBox(KEY);
        assertFalse(box.seal("same").equals(box.seal("same")));
        String sealed = box.seal("secret");
        char last = sealed.charAt(sealed.length() - 5);
        String tampered = sealed.substring(0, sealed.length() - 5) + (last == 'A' ? 'B' : 'A') + sealed.substring(sealed.length() - 4);
        assertTrue(box.open(tampered).isEmpty());
        assertTrue(box.open("not base64 !!").isEmpty());
        assertTrue(box.open("").isEmpty());
    }

    @Test
    void shortKeysAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new SecretBox("short"));
        assertThrows(IllegalArgumentException.class, () -> new SecretBox(null));
    }

    @Test
    void recoveryCodesAreUniqueReadableAndNormalized() {
        List<String> codes = RecoveryCodes.generate(8);
        assertEquals(8, codes.size());
        assertEquals(8, codes.stream().distinct().count());
        for (String c : codes) {
            assertTrue(c.matches("[A-HJKMNP-Z2-9]{5}-[A-HJKMNP-Z2-9]{5}"), c);
            assertEquals(c.replace("-", ""), RecoveryCodes.normalize(c.toLowerCase()));
        }
        assertEquals("", RecoveryCodes.normalize("123456"), "a 6-digit app code is not a recovery code");
        assertEquals("", RecoveryCodes.normalize(null));
        assertTrue(RecoveryCodes.looksLikeRecoveryCode("abcde 23456"));
    }
}
