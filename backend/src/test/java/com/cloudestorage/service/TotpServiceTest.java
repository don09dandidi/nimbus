package com.cloudestorage.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

// vectorii de test oficiali din RFC 6238, anexa B (SHA-1, ultimele 6 cifre din codurile de 8)
class TotpServiceTest {

    private final TotpService totp = new TotpService();
    private final String rfcSecret = TotpService.base32Encode("12345678901234567890".getBytes(StandardCharsets.US_ASCII));

    @Test
    void matchesRfc6238Vectors() {
        assertEquals("287082", totp.codeAtStep(rfcSecret, 59 / 30));
        assertEquals("081804", totp.codeAtStep(rfcSecret, 1111111109L / 30));
        assertEquals("005924", totp.codeAtStep(rfcSecret, 1234567890L / 30));
        assertEquals("279037", totp.codeAtStep(rfcSecret, 2000000000L / 30));
    }

    @Test
    void acceptsCurrentCodeAndRejectsOldOrMalformed() {
        String secret = totp.generateSecret();
        long now = System.currentTimeMillis();
        long step = now / 30_000;
        assertTrue(totp.matchingStep(secret, totp.codeAtStep(secret, step), now) > 0);
        assertTrue(totp.matchingStep(secret, totp.codeAtStep(secret, step - 1), now) > 0, "toleranță ±1 pas");
        assertEquals(-1, totp.matchingStep(secret, totp.codeAtStep(secret, step - 5), now));
        assertEquals(-1, totp.matchingStep(secret, "abc123", now));
        assertEquals(-1, totp.matchingStep(secret, null, now));
    }

    @Test
    void base32RoundTrip() {
        byte[] data = "CloudEStorage!".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(data, TotpService.base32Decode(TotpService.base32Encode(data)));
    }

    @Test
    void otpauthUriContainsIssuerAndSecret() {
        String uri = totp.otpauthUri("CloudEStorage", "demo user", "ABC");
        assertTrue(uri.startsWith("otpauth://totp/CloudEStorage:demo%20user?secret=ABC"));
        assertTrue(uri.contains("issuer=CloudEStorage"));
    }
}
