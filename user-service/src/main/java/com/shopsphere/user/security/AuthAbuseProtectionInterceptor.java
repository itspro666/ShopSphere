package com.shopsphere.user.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * Redis-backed throttling for public credential and OTP endpoints.
 *
 * The Cloudflare client address is accepted only when the deployment explicitly enables
 * the trusted-ingress contract. Otherwise the socket peer address is used.
 */
@Component
public class AuthAbuseProtectionInterceptor implements HandlerInterceptor {
    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL = new DefaultRedisScript<>(
            "local n = redis.call('INCR', KEYS[1]); " +
            "if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; return n",
            Long.class);

    private static final String PREFIX = "shopsphere:security:auth-rate:";
    private final StringRedisTemplate redis;
    private final boolean trustCloudflareConnectingIp;

    public AuthAbuseProtectionInterceptor(
            StringRedisTemplate redis,
            @Value("${app.security.auth-rate-limit-trust-cf-connecting-ip:false}")
            boolean trustCloudflareConnectingIp) {
        this.redis = redis;
        this.trustCloudflareConnectingIp = trustCloudflareConnectingIp;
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

        final String source;
        try {
            source = sourceAddress(request);
        } catch (IllegalArgumentException invalidTrustedAddress) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST,
                    "Invalid trusted client address");
            return false;
        }

        String key = PREFIX + endpoint + ":" + sha256(source);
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

    private String sourceAddress(HttpServletRequest request) {
        String remoteAddress = request.getRemoteAddr();
        if (!trustCloudflareConnectingIp) {
            return remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress;
        }

        String forwardedAddress = request.getHeader("CF-Connecting-IP");
        if (forwardedAddress == null || forwardedAddress.isBlank()) {
            return remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress;
        }

        String candidate = forwardedAddress.trim();
        if (candidate.length() > 45 || !candidate.matches("[0-9A-Fa-f:.]+")) {
            throw new IllegalArgumentException("Malformed CF-Connecting-IP");
        }

        // A colon is required before invoking InetAddress: this guarantees the value is
        // parsed as an IPv6 literal rather than treated as a DNS hostname.
        if (candidate.indexOf(':') >= 0) {
            try {
                return InetAddress.getByName(candidate).getHostAddress();
            } catch (UnknownHostException invalidAddress) {
                throw new IllegalArgumentException("Malformed CF-Connecting-IP", invalidAddress);
            }
        }

        // Parse IPv4 ourselves; never permit InetAddress to resolve a bare hostname or
        // a shortened numeric form such as "127.1".
        String[] octets = candidate.split("\\\\.", -1);
        if (octets.length != 4) {
            throw new IllegalArgumentException("Malformed CF-Connecting-IP");
        }
        StringBuilder normalized = new StringBuilder();
        for (int index = 0; index < octets.length; index++) {
            String octet = octets[index];
            if (octet.isEmpty() || octet.length() > 3 || !octet.matches("[0-9]+")) {
                throw new IllegalArgumentException("Malformed CF-Connecting-IP");
            }
            int value;
            try {
                value = Integer.parseInt(octet);
            } catch (NumberFormatException invalidOctet) {
                throw new IllegalArgumentException("Malformed CF-Connecting-IP", invalidOctet);
            }
            if (value > 255) {
                throw new IllegalArgumentException("Malformed CF-Connecting-IP");
            }
            if (index > 0) normalized.append('.');
            normalized.append(value);
        }
        return normalized.toString();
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
