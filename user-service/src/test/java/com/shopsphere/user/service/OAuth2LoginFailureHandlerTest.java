package com.shopsphere.user.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import static org.mockito.Mockito.*;

class OAuth2LoginFailureHandlerTest {

    @Test
    void invalidatesOAuthSessionAndUsesGenericNoStoreFailureRedirect() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        HttpSession session = mock(HttpSession.class);
        when(request.getSession(false)).thenReturn(session);

        OAuth2LoginFailureHandler handler =
                new OAuth2LoginFailureHandler("https://shop.example.com/login");

        handler.onAuthenticationFailure(request, response,
                new OAuth2AuthenticationException(new OAuth2Error("provider_error"),
                        "sensitive provider diagnostic"));

        verify(session).invalidate();
        verify(response).setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        verify(response).setHeader("Pragma", "no-cache");
        verify(response).setHeader("Referrer-Policy", "no-referrer");
        verify(response).sendRedirect("https://shop.example.com/login?oauth_error=1");
        verify(response, never()).sendRedirect(contains("sensitive"));
    }

    @Test
    void handlesFailureWhenNoOAuthSessionExists() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getSession(false)).thenReturn(null);

        OAuth2LoginFailureHandler handler =
                new OAuth2LoginFailureHandler("https://shop.example.com/login");

        handler.onAuthenticationFailure(request, response,
                new OAuth2AuthenticationException(new OAuth2Error("provider_error")));

        verify(response).sendRedirect("https://shop.example.com/login?oauth_error=1");
        verifyNoInteractions(mock(HttpSession.class));
    }
}
