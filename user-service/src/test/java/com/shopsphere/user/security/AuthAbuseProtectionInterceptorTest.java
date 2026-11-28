package com.shopsphere.user.security;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthAbuseProtectionInterceptorTest {

    @Test
    void allowsLoginWithinConfiguredWindow() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(20L);
        AuthAbuseProtectionInterceptor interceptor = new AuthAbuseProtectionInterceptor(redis);
        MockHttpServletRequest request = request("/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals(200, response.getStatus());
    }

    @Test
    void rejectsLoginAboveLimitWithRetryAfter() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(21L);
        AuthAbuseProtectionInterceptor interceptor = new AuthAbuseProtectionInterceptor(redis);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/api/auth/login"), response, new Object()));
        assertEquals(429, response.getStatus());
        assertEquals("300", response.getHeader("Retry-After"));
    }

    @Test
    void failsClosedWhenRedisDoesNotReturnCounter() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(null);
        AuthAbuseProtectionInterceptor interceptor = new AuthAbuseProtectionInterceptor(redis);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/api/auth/login"), response, new Object()));
        assertEquals(503, response.getStatus());
    }

    @Test
    void failsClosedWithServiceUnavailableWhenRedisThrows() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("Redis unavailable"));
        AuthAbuseProtectionInterceptor interceptor = new AuthAbuseProtectionInterceptor(redis);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/api/auth/login"), response, new Object()));
        assertEquals(503, response.getStatus());
    }

    @Test
    void appliesHourlyOtpLimitToPublicOtpRequestEndpoints() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(DefaultRedisScript.class), anyList(), anyString())).thenReturn(11L);
        AuthAbuseProtectionInterceptor interceptor = new AuthAbuseProtectionInterceptor(redis);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request("/api/auth/register/request-otp"), response, new Object()));
        assertEquals("3600", response.getHeader("Retry-After"));
    }

    @Test
    void doesNotThrottleUnlistedAuthEndpoints() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        AuthAbuseProtectionInterceptor interceptor = new AuthAbuseProtectionInterceptor(redis);

        assertTrue(interceptor.preHandle(request("/api/auth/register/verify-otp"),
                new MockHttpServletResponse(), new Object()));
        verifyNoInteractions(redis);
    }

    private MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr("192.0.2.10");
        return request;
    }
}
