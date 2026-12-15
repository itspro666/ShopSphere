package com.shopsphere.common.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void legacyAdminTokenDoesNotReceiveAdminAuthority() throws Exception {
        JwtTokenService tokens = mock(JwtTokenService.class);
        when(tokens.verify("legacy-token")).thenReturn(new JwtPrincipal(
                "admin-1", "admin@example.com", false, Set.of("ADMIN")));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokens);
        MockHttpServletRequest request = request("legacy-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().stream()
                .noneMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority())));
        verify(chain).doFilter(request, response);
    }

    @Test
    void explicitlyMfaAuthenticatedAdminReceivesAdminAuthority() throws Exception {
        JwtTokenService tokens = mock(JwtTokenService.class);
        when(tokens.verify("mfa-token")).thenReturn(new JwtPrincipal(
                "admin-1", "admin@example.com", false, Set.of("ADMIN"), true));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokens);
        MockHttpServletRequest request = request("mfa-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority())));
        verify(chain).doFilter(request, response);
    }

    @Test
    void invalidBearerTokenStopsRequestWithUnauthorizedResponse() throws Exception {
        JwtTokenService tokens = mock(JwtTokenService.class);
        when(tokens.verify("invalid-token")).thenThrow(new IllegalArgumentException("invalid"));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokens);
        MockHttpServletRequest request = request("invalid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(chain);
    }

    private MockHttpServletRequest request(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }
}
