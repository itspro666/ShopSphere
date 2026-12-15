package com.shopsphere.user.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

/**
 * Durable-across-DB-rollback replay claims for accepted administrator TOTP steps.
 * A step remains acceptable for at most 90 seconds with the configured +/-1
 * window; the three-minute Redis TTL outlives that window.
 */
@Component
public class AdminMfaReplayGuard {
    private static final String KEY_PREFIX = "shopsphere:admin-mfa:totp-step:";
    private static final Duration CLAIM_TTL = Duration.ofMinutes(3);

    private final StringRedisTemplate redis;

    public AdminMfaReplayGuard(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void claim(String userId, long acceptedStep) {
        String key = KEY_PREFIX + userId + ":" + acceptedStep;
        try {
            Boolean claimed = redis.opsForValue().setIfAbsent(key, "1", CLAIM_TTL);
            if (!Boolean.TRUE.equals(claimed)) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Authenticator code has already been used; wait for a new code");
            }
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA replay protection is unavailable", failure);
        }
    }
}
