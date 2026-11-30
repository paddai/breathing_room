package com.breathingroom.backend.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TotpTest {

    // RFC 6238 appendix B test secret ("12345678901234567890"); expected values are the published 8-digit codes cut to 6 digits.
    private static final byte[] RFC = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void matchesPublishedRfc6238Vectors() {
        assertEquals("287082", Totp.code(RFC, Totp.stepAt(59L)));
        assertEquals("081804", Totp.code(RFC, Totp.stepAt(1111111109L)));
        assertEquals("050471", Totp.code(RFC, Totp.stepAt(1111111111L)));
        assertEquals("005924", Totp.code(RFC, Totp.stepAt(1234567890L)));
        assertEquals("279037", Totp.code(RFC, Totp.stepAt(2000000000L)));
        assertEquals("353130", Totp.code(RFC, Totp.stepAt(20000000000L)));
    }

    @Test
    void acceptsTheCurrentCodeAndSmallClockDrift() {
        long now = 1111111111L;
        long step = Totp.stepAt(now);
        assertEquals(step, Totp.verify(RFC, Totp.code(RFC, step), now, 1, -1));
        assertEquals(step - 1, Totp.verify(RFC, Totp.code(RFC, step - 1), now, 1, -1));
        assertEquals(step + 1, Totp.verify(RFC, Totp.code(RFC, step + 1), now, 1, -1));
        assertEquals(-1, Totp.verify(RFC, Totp.code(RFC, step + 2), now, 1, -1), "too far away");
    }

    @Test
    void aCodeCannotBeUsedTwice() {
        long now = 1111111111L;
        long step = Totp.stepAt(now);
        String code = Totp.code(RFC, step);
        assertEquals(step, Totp.verify(RFC, code, now, 1, -1));
        assertEquals(-1, Totp.verify(RFC, code, now, 1, step), "same step again is a replay");
    }

    @Test
    void rejectsWrongAndMalformedCodes() {
        long now = 1111111111L;
        assertEquals(-1, Totp.verify(RFC, "000000", now, 1, -1));
        assertEquals(-1, Totp.verify(RFC, "12345", now, 1, -1));
        assertEquals(-1, Totp.verify(RFC, "abcdef", now, 1, -1));
        assertEquals(-1, Totp.verify(RFC, null, now, 1, -1));
        assertEquals(-1, Totp.verify(RFC, "", now, 1, -1));
    }

    @Test
    void spacesAndDashesInTheTypedCodeAreIgnored() {
        long now = 1111111111L;
        String c = Totp.code(RFC, Totp.stepAt(now));
        assertEquals("050471", c);
        assertEquals(Totp.stepAt(now), Totp.verify(RFC, "050 471", now, 1, -1));
        assertEquals(Totp.stepAt(now), Totp.verify(RFC, "050-471", now, 1, -1));
    }

    @Test
    void secretsAreRandomAndBase32RoundTrips() {
        byte[] a = Totp.newSecret();
        byte[] b = Totp.newSecret();
        assertEquals(20, a.length);
        assertFalse(java.util.Arrays.equals(a, b));
        assertTrue(java.util.Arrays.equals(a, Base32.decode(Base32.encode(a))));
        assertEquals("MFRGGZDFMZTWQ2LK", Base32.encode("abcdefghij".getBytes(StandardCharsets.US_ASCII)));
        assertTrue(java.util.Arrays.equals("abcdefghij".getBytes(StandardCharsets.US_ASCII), Base32.decode("mfrg gzdf-mztw q2lk")));
        assertThrows(IllegalArgumentException.class, () -> Base32.decode("not*base32"));
    }

    @Test
    void otpauthLinkCarriesIssuerAccountAndSettings() {
        String uri = Totp.otpauthUri("Breathing Room", "me@example.com", "JBSWY3DPEHPK3PXP");
        assertTrue(uri.startsWith("otpauth://totp/Breathing%20Room:me%40example.com?secret=JBSWY3DPEHPK3PXP"));
        assertTrue(uri.contains("issuer=Breathing%20Room") && uri.contains("digits=6") && uri.contains("period=30"));
    }
}
