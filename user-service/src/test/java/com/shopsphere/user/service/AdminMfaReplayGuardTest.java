package com.shopsphere.user.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminMfaReplayGuardTest {

    @SuppressWarnings("unchecked")
    @Test
    void atomicallyClaimsAcceptedTotpStepWithReplayWindowTtl() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent("shopsphere:admin-mfa:totp-step:admin-1:123456", "1",
                Duration.ofMinutes(3))).thenReturn(true);

        AdminMfaReplayGuard guard = new AdminMfaReplayGuard(redis);

        assertDoesNotThrow(() -> guard.claim("admin-1", 123456L));
        verify(values).setIfAbsent("shopsphere:admin-mfa:totp-step:admin-1:123456", "1",
                Duration.ofMinutes(3));
    }

    @SuppressWarnings("unchecked")
    @Test
    void rejectsASecondClaimForTheSameTotpStep() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), eq(Duration.ofMinutes(3))))
                .thenReturn(false);

        AdminMfaReplayGuard guard = new AdminMfaReplayGuard(redis);

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> guard.claim("admin-1", 123456L));
        assertEquals(401, failure.getStatusCode().value());
    }

    @SuppressWarnings("unchecked")
    @Test
    void failsClosedWhenRedisCannotConfirmTheReplayClaim() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), eq(Duration.ofMinutes(3))))
                .thenReturn(null);

        AdminMfaReplayGuard guard = new AdminMfaReplayGuard(redis);

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> guard.claim("admin-1", 123456L));
        assertEquals(401, failure.getStatusCode().value());
    }

    @SuppressWarnings("unchecked")
    @Test
    void failsClosedWhenRedisIsUnavailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), eq("1"), eq(Duration.ofMinutes(3))))
                .thenThrow(new IllegalStateException("Redis unavailable"));

        AdminMfaReplayGuard guard = new AdminMfaReplayGuard(redis);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> guard.claim("admin-1", 123456L));
        assertEquals("Administrator MFA replay protection is unavailable", failure.getMessage());
        assertNotNull(failure.getCause());
    }
}
