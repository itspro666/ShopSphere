package com.shopsphere.user.security;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthAbuseProtectionInterceptorTest {

    @Test
    void allowsLoginWithinConfiguredWindow() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(20L);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, false);
        MockHttpServletRequest request = request("/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals(200, response.getStatus());
    }

    @Test
    void rejectsLoginAboveLimitWithRetryAfter() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(21L);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, false);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/api/auth/login"), response, new Object()));
        assertEquals(429, response.getStatus());
        assertEquals("300", response.getHeader("Retry-After"));
    }

    @Test
    void failsClosedWhenRedisDoesNotReturnCounter() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(null);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, false);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/api/auth/login"), response, new Object()));
        assertEquals(503, response.getStatus());
    }

    @Test
    void failsClosedWithServiceUnavailableWhenRedisThrows() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("Redis unavailable"));
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, false);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/api/auth/login"), response, new Object()));
        assertEquals(503, response.getStatus());
    }

    @Test
    void appliesHourlyOtpLimitToPublicOtpRequestEndpoints() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(11L);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, false);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/api/auth/register/request-otp"), response, new Object()));
        assertEquals("3600", response.getHeader("Retry-After"));
    }

    @Test
    void doesNotThrottleUnlistedAuthEndpoints() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, false);

        assertTrue(interceptor.preHandle(request("/api/auth/register/verify-otp"),
                new MockHttpServletResponse(), new Object()));
        verifyNoInteractions(redis);
    }

    @Test
    void usesCloudflareAddressWhenTrustedIngressIsExplicitlyEnabled() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(1L);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, true);
        MockHttpServletRequest request = request("/api/auth/login");
        request.addHeader("CF-Connecting-IP", "203.0.113.7");

        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));

        org.mockito.ArgumentCaptor<List<String>> keys = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(redis).execute(any(DefaultRedisScript.class), keys.capture(), anyString());
        assertEquals("shopsphere:security:auth-rate:login:" + sha256("203.0.113.7"),
                keys.getValue().get(0));
    }

    @Test
    void ignoresSpoofedCloudflareHeaderWhenTrustedIngressIsDisabled() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(1L);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, false);
        MockHttpServletRequest request = request("/api/auth/login");
        request.addHeader("CF-Connecting-IP", "203.0.113.7");

        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));

        org.mockito.ArgumentCaptor<List<String>> keys = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(redis).execute(any(DefaultRedisScript.class), keys.capture(), anyString());
        assertEquals("shopsphere:security:auth-rate:login:" + sha256("192.0.2.10"),
                keys.getValue().get(0));
    }

    @Test
    void rejectsMalformedCloudflareAddressWhenTrustedIngressIsEnabled() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, true);
        MockHttpServletRequest request = request("/api/auth/login");
        request.addHeader("CF-Connecting-IP", "attacker.example, 203.0.113.7");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(400, response.getStatus());
        verifyNoInteractions(redis);
    }

    @Test
    void rejectsHostnameLikeHexValueWithoutAttemptingRedisLookup() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AuthAbuseProtectionInterceptor interceptor = interceptor(redis, true);
        MockHttpServletRequest request = request("/api/auth/login");
        request.addHeader("CF-Connecting-IP", "deadbeef");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(400, response.getStatus());
        verifyNoInteractions(redis);
    }

    private AuthAbuseProtectionInterceptor interceptor(StringRedisTemplate redis, boolean trustProxy) {
        return new AuthAbuseProtectionInterceptor(redis, trustProxy);
    }

    private MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr("192.0.2.10");
        return request;
    }

    private String sha256(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }
}
