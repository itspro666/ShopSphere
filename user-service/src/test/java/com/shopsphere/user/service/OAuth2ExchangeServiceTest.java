package com.shopsphere.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.user.api.AuthDtos.AuthResponse;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OAuth2ExchangeServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void exchangesOneTimeCodeAndReturnsAuthResponse() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.getAndDelete("shopsphere:oauth:exchange:Abcdefghijklmnopqrstuvwxyz_1234567890123456"))
                .thenReturn("""
                        {"accessToken":"jwt","tokenType":"Bearer","expiresIn":900,
                         "userId":"user-1","email":"customer@example.com",
                         "phoneVerified":false,"role":"CUSTOMER"}
                        """);

        OAuth2ExchangeService service = new OAuth2ExchangeService(redis, new ObjectMapper());
        AuthResponse response = service.exchange("Abcdefghijklmnopqrstuvwxyz_1234567890123456");

        assertEquals("jwt", response.accessToken());
        assertEquals("CUSTOMER", response.role());
        verify(values).getAndDelete("shopsphere:oauth:exchange:Abcdefghijklmnopqrstuvwxyz_1234567890123456");
    }

    @Test
    void rejectsMalformedCodeBeforeRedisLookup() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        OAuth2ExchangeService service = new OAuth2ExchangeService(redis, new ObjectMapper());

        assertThrows(IllegalArgumentException.class, () -> service.exchange("bad"));
        verifyNoInteractions(redis);
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsAlreadyConsumedOrExpiredCode() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.getAndDelete(anyString())).thenReturn(null);

        OAuth2ExchangeService service = new OAuth2ExchangeService(redis, new ObjectMapper());
        assertThrows(IllegalArgumentException.class,
                () -> service.exchange("Abcdefghijklmnopqrstuvwxyz_1234567890123456"));
    }
}
