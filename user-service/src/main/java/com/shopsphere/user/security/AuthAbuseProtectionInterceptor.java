package com.shopsphere.user.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * Redis-backed, per-source throttling for public credential and OTP endpoints.
 * Uses the socket peer address; forwarded headers are deliberately not trusted here.
 */
@Component
public class AuthAbuseProtectionInterceptor implements HandlerInterceptor {
    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL = new DefaultRedisScript<>(
            "local n = redis.call('INCR', KEYS[1]); " +
            "if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; return n",
            Long.class);

    private static final String PREFIX = "shopsphere:security:auth-rate:";
    private final StringRedisTemplate redis;

    public AuthAbuseProtectionInterceptor(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = request.getRequestURI();
        String endpoint;
        int limit;
        int windowSeconds;

        if ("/api/auth/login".equals(path)) {
            endpoint = "login";
            limit = 20;
            windowSeconds = 300;
        } else if ("/api/auth/register/request-otp".equals(path)
                || "/api/auth/password/forgot/request-otp".equals(path)
                || "/api/auth/phone/request-otp".equals(path)) {
            endpoint = "otp";
            limit = 10;
            windowSeconds = 3600;
        } else {
            return true;
        }

        // Do not trust X-Forwarded-For unless a trusted-proxy contract is explicitly configured.
        String source = request.getRemoteAddr();
        String key = PREFIX + endpoint + ":" + sha256(source == null ? "unknown" : source);
        Long count;
        try {
            count = redis.execute(INCREMENT_WITH_TTL, List.of(key), Integer.toString(windowSeconds));
        } catch (DataAccessException unavailable) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "Authentication protection is temporarily unavailable");
            return false;
        }

        // Redis is security-critical for these endpoints: fail closed rather than silently
        // disabling abuse protection during a Redis outage.
        if (count == null) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "Authentication protection is temporarily unavailable");
            return false;
        }
        if (count > limit) {
            response.setHeader("Retry-After", Integer.toString(windowSeconds));
            response.setHeader("Cache-Control", "no-store");
            response.sendError(429, "Too many requests. Please try again later.");
            return false;
        }
        return true;
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}
