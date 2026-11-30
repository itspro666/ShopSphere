package com.shopsphere.common.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtTokenServiceTest {
    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private JwtTokenService tokens;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenReturn(null);
        tokens = new JwtTokenService(
                "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
                "shopsphere-test",
                900,
                redis
        );
    }

    @Test
    void issuedTokenIsAcceptedWhileItsVersionIsCurrent() {
        String token = tokens.issue("user-1", "customer@example.com", false, List.of("CUSTOMER"));

        JwtPrincipal principal = tokens.verify(token);

        assertEquals("user-1", principal.userId());
        assertEquals("customer@example.com", principal.email());
        verify(values, atLeast(2)).get("shopsphere:security:token-version:user-1");
    }

    @Test
    void revokingSessionsInvalidatesPreviouslyIssuedToken() {
        String token = tokens.issue("user-1", "customer@example.com", false, List.of("CUSTOMER"));
        when(values.get("shopsphere:security:token-version:user-1"))
                .thenReturn("0", "1");
        when(values.increment("shopsphere:security:token-version:user-1")).thenReturn(1L);

        tokens.revokeAllSessions("user-1");

        assertThrows(IllegalArgumentException.class, () -> tokens.verify(token));
        verify(values).increment("shopsphere:security:token-version:user-1");
    }

    @Test
    void tokenIssuedAfterRevocationUsesNewVersion() {
        when(values.get("shopsphere:security:token-version:user-1")).thenReturn("1");
        String token = tokens.issue("user-1", "customer@example.com", false, List.of("CUSTOMER"));

        assertEquals("user-1", tokens.verify(token).userId());
    }

    @Test
    void tokenIssuanceRejectsMissingIdentityAndRoles() {
        assertThrows(IllegalArgumentException.class,
                () -> tokens.issue(" ", "customer@example.com", false, List.of("CUSTOMER")));
        assertThrows(IllegalArgumentException.class,
                () -> tokens.issue("user-1", " ", false, List.of("CUSTOMER")));
        assertThrows(IllegalArgumentException.class,
                () -> tokens.issue("user-1", "customer@example.com", false, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> tokens.issue("user-1", "customer@example.com", false, java.util.Arrays.asList("CUSTOMER", null)));
    }

    @Test
    void malformedRedisTokenVersionFailsClosed() {
        when(values.get("shopsphere:security:token-version:user-1")).thenReturn("not-a-number");

        assertThrows(IllegalStateException.class,
                () -> tokens.issue("user-1", "customer@example.com", false, List.of("CUSTOMER")));
    }

    @Test
    void revocationFailsClosedWhenRedisDoesNotConfirmIncrement() {
        when(values.increment("shopsphere:security:token-version:user-1")).thenReturn(null);

        assertThrows(IllegalStateException.class, () -> tokens.revokeAllSessions("user-1"));
    }

    @Test
    void revocationFailsClosedWhenRedisIsUnavailable() {
        when(values.get(anyString())).thenThrow(new IllegalStateException("Redis unavailable"));

        assertThrows(IllegalStateException.class,
                () -> tokens.issue("user-1", "customer@example.com", false, List.of("CUSTOMER")));
        assertThrows(IllegalStateException.class, () -> tokens.revokeAllSessions("user-1"));
    }
    @Test
    void adminTokenWithoutMfaAssertionHasNoEffectiveAdminRole() {
        String token = tokens.issue("admin-1", "admin@example.com", false, List.of("ADMIN"));

        JwtPrincipal principal = tokens.verify(token);

        assertFalse(principal.adminMfaAuthenticated());
        assertFalse(principal.roles().contains("ADMIN"));
    }

    @Test
    void adminTokenWithExplicitMfaAssertionRetainsAdminRole() {
        String token = tokens.issue("admin-1", "admin@example.com", false,
                List.of("ADMIN"), true);

        JwtPrincipal principal = tokens.verify(token);

        assertTrue(principal.adminMfaAuthenticated());
        assertTrue(principal.roles().contains("ADMIN"));
    }

    @Test
    void manuallyConstructedPrincipalCannotRetainAdminRoleWithoutMfa() {
        JwtPrincipal principal = new JwtPrincipal("admin-1", "admin@example.com", false,
                java.util.Set.of("CUSTOMER", "ADMIN"));

        assertFalse(principal.adminMfaAuthenticated());
        assertFalse(principal.roles().contains("ADMIN"));
        assertTrue(principal.roles().contains("CUSTOMER"));
    }

    @Test
    void mfaAssertionCannotBeIssuedForCustomerOnlyToken() {
        assertThrows(IllegalArgumentException.class,
                () -> tokens.issue("user-1", "customer@example.com", false,
                        List.of("CUSTOMER"), true));
    }

}
