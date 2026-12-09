package com.shopsphere.user.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class AdminTotpServiceTest {
    private static final String RFC_6238_SHA1_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    @Test
    void verifiesRfc6238Sha1SixDigitVectorAtUnixTime59() {
        AdminTotpService service = new AdminTotpService(
                Clock.fixed(Instant.ofEpochSecond(59), ZoneOffset.UTC));

        var result = service.verify(RFC_6238_SHA1_SECRET, "287082", -1L);

        assertTrue(result.isPresent());
        assertEquals(1L, result.getAsLong());
    }

    @Test
    void acceptsThePreviousStepWithinOneStepWindow() {
        AdminTotpService service = new AdminTotpService(
                Clock.fixed(Instant.ofEpochSecond(89), ZoneOffset.UTC));

        var result = service.verify(RFC_6238_SHA1_SECRET, "287082", -1L);

        assertTrue(result.isPresent());
        assertEquals(1L, result.getAsLong());
    }

    @Test
    void rejectsReplayAndMalformedCodes() {
        AdminTotpService service = new AdminTotpService(
                Clock.fixed(Instant.ofEpochSecond(59), ZoneOffset.UTC));

        assertTrue(service.verify(RFC_6238_SHA1_SECRET, "287082", 1L).isEmpty());
        assertTrue(service.verify(RFC_6238_SHA1_SECRET, "28708", -1L).isEmpty());
        assertTrue(service.verify(RFC_6238_SHA1_SECRET, "999999", -1L).isEmpty());
    }

    @Test
    void rejectsMalformedBase32Secret() {
        AdminTotpService service = new AdminTotpService(
                Clock.fixed(Instant.ofEpochSecond(59), ZoneOffset.UTC));

        assertThrows(IllegalArgumentException.class,
                () -> service.verify("NOT*BASE32", "287082", -1L));
    }
}
