package com.shopsphere.user.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminMfaReplayGuardTest {

    @SuppressWarnings("unchecked")
    @Test
    void claimsAcceptedStepAtomicallyWithThreeMinuteTtl() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent("shopsphere:admin-mfa:totp-step:admin-1:12345",
                "1", Duration.ofMinutes(3))).thenReturn(true);

        new AdminMfaReplayGuard(redis).claim("admin-1", 12345L);

        verify(values).setIfAbsent("shopsphere:admin-mfa:totp-step:admin-1:12345",
                "1", Duration.ofMinutes(3));
    }

    @SuppressWarnings("unchecked")
    @Test
    void rejectsAlreadyClaimedStep() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), eq(Duration.ofMinutes(3)))).thenReturn(false);

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> new AdminMfaReplayGuard(redis).claim("admin-1", 12345L));

        assertEquals(HttpStatus.UNAUTHORIZED, failure.getStatusCode());
    }

    @SuppressWarnings("unchecked")
    @Test
    void failsClosedWhenRedisCannotClaimStep() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new IllegalStateException("redis unavailable"));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new AdminMfaReplayGuard(redis).claim("admin-1", 12345L));

        assertTrue(failure.getMessage().contains("replay protection"));
    }
}
