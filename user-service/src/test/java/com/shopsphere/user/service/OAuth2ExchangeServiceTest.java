package com.shopsphere.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.user.api.AuthDtos.LoginResult;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OAuth2ExchangeServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void exchangesOneTimeCodeAndReturnsCustomerLoginResult() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.getAndDelete("shopsphere:oauth:exchange:Abcdefghijklmnopqrstuvwxyz_1234567890123456"))
                .thenReturn("""
                        {"status":"AUTHENTICATED","auth":{"accessToken":"jwt","tokenType":"Bearer","expiresIn":900,
                         "userId":"user-1","email":"customer@example.com",
                         "phoneVerified":false,"role":"CUSTOMER"},"mfaTicket":null,"ticketExpiresInSeconds":0}
                        """);

        OAuth2ExchangeService service = new OAuth2ExchangeService(redis, new ObjectMapper());
        LoginResult response = service.exchange("Abcdefghijklmnopqrstuvwxyz_1234567890123456");

        assertEquals("AUTHENTICATED", response.status());
        assertEquals("jwt", response.auth().accessToken());
        assertEquals("CUSTOMER", response.auth().role());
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
