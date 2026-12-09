package com.shopsphere.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.domain.UserAccount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OAuth2LoginSuccessHandlerTest {

    @Test
    @SuppressWarnings("unchecked")
    void callbackUsesLinkedProviderSubjectInsteadOfChangedProviderEmail() throws Exception {
        SocialAccountService accounts = mock(SocialAccountService.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        AdminMfaService adminMfa = mock(AdminMfaService.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);

        UserAccount linkedAccount = new UserAccount(
                "local-account-1", "Local Customer", "local@example.com", "password-hash", null);
        when(accounts.resolve("google", "provider-subject-123", null, null, false))
                .thenReturn(linkedAccount);
        when(tokens.issue(eq("local-account-1"), eq("local@example.com"), eq(false), anyList()))
                .thenReturn("local-account-jwt");
        when(tokens.getExpirySeconds()).thenReturn(900L);

        OAuth2LoginSuccessHandler handler = new OAuth2LoginSuccessHandler(
                accounts, tokens, adminMfa, redis, new ObjectMapper(),
                "https://shop.example.com/oauth/callback");
        DefaultOAuth2User principal = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("id", "provider-subject-123",
                        "email", "different-provider-email@example.com",
                        "name", "Provider Name"),
                "id");
        OAuth2AuthenticationToken authentication = new OAuth2AuthenticationToken(
                principal, principal.getAuthorities(), "google");
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        HttpSession session = mock(HttpSession.class);
        when(request.getSession(false)).thenReturn(session);

        handler.onAuthenticationSuccess(request, response, authentication);

        verify(accounts).resolve("google", "provider-subject-123", null, null, false);
        verify(tokens).issue("local-account-1", "local@example.com", false, List.of("CUSTOMER"));
        verify(tokens, never()).issue(anyString(), eq("different-provider-email@example.com"), anyBoolean(), anyList());
        verify(session).invalidate();
        verify(response).setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        verify(response).setHeader("Pragma", "no-cache");
        verify(response).setHeader("Referrer-Policy", "no-referrer");
        verify(response).sendRedirect(contains("#code="));
        verify(values).set(startsWith("shopsphere:oauth:exchange:"), anyString(), eq(Duration.ofSeconds(60)));
    }
}
