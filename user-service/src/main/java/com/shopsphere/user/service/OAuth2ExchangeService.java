package com.shopsphere.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.user.api.AuthDtos.AuthResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class OAuth2ExchangeService {
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public OAuth2ExchangeService(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    public AuthResponse exchange(String code) {
        if (code == null || !code.matches("[A-Za-z0-9_-]{40,50}")) {
            throw new IllegalArgumentException("Invalid or expired sign-in code.");
        }
        // GETDEL makes the short-lived authorization code single-use.
        String payload = redis.opsForValue().getAndDelete("shopsphere:oauth:exchange:" + code);
        if (payload == null) {
            throw new IllegalArgumentException("Invalid or expired sign-in code.");
        }
        try {
            return mapper.readValue(payload, AuthResponse.class);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to complete social sign-in.", exception);
        }
    }
}
