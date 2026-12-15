package com.shopsphere.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.api.AuthDtos.AuthResponse;
import com.shopsphere.user.api.AuthDtos.LoginResult;
import com.shopsphere.user.domain.UserAccount;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

@Component
public class OAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {
    private static final Duration CODE_TTL = Duration.ofSeconds(60);

    private final SocialAccountService accounts;
    private final JwtTokenService tokens;
    private final AdminMfaService adminMfa;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final String frontendSuccessUrl;
    private final SecureRandom random = new SecureRandom();

    public OAuth2LoginSuccessHandler(
            SocialAccountService accounts,
            JwtTokenService tokens,
            AdminMfaService adminMfa,
            StringRedisTemplate redis,
            ObjectMapper mapper,
            @Value("${app.oauth2.frontend-success-url}") String frontendSuccessUrl) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.adminMfa = adminMfa;
        this.redis = redis;
        this.mapper = mapper;
        this.frontendSuccessUrl = frontendSuccessUrl;
    }

    private String stringAttribute(OAuth2User principal, String key) {
        Object value = principal.getAttribute(key);
        return value instanceof String text ? text : null;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication)
            throws IOException, ServletException {
        if (!(authentication instanceof OAuth2AuthenticationToken oauthToken)
                || !(authentication.getPrincipal() instanceof OAuth2User principal)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        // The provider subject is the identity that was linked during OAuth user loading.
        // Never re-resolve the local account from the provider's mutable email attribute:
        // an email change must not redirect an already-linked identity to another account.
        String subject = principal instanceof OidcUser oidcUser
                ? oidcUser.getSubject()
                : stringAttribute(principal, "id");
        if (subject == null || subject.isBlank()) {
            subject = stringAttribute(principal, "sub");
        }
        if (subject == null || subject.isBlank()) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        final UserAccount user;
        try {
            // Both OAuth user services have already established this provider+subject link.
            // Passing no email makes this callback fail closed if no link exists.
            user = accounts.resolve(oauthToken.getAuthorizedClientRegistrationId(),
                    subject, null, null, false);
        } catch (OAuth2AuthenticationException invalidIdentity) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        if (!user.isEnabled() || !user.isEmailVerified()) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        LoginResult result;
        if ("ADMIN".equals(user.getRole())) {
            boolean enrolled = adminMfa.isEnabled(user.getId());
            String ticket = adminMfa.issueLoginTicket(user, !enrolled);
            result = LoginResult.adminMfaRequired(
                    enrolled ? "ADMIN_MFA_REQUIRED" : "ADMIN_MFA_ENROLLMENT_REQUIRED",
                    ticket, 300);
        } else {
            String jwt = tokens.issue(user.getId(), user.getEmail(), user.isPhoneVerified(),
                    List.of(user.getRole()));
            AuthResponse auth = new AuthResponse(jwt, "Bearer", tokens.getExpirySeconds(),
                    user.getId(), user.getEmail(), user.isPhoneVerified(), user.getRole());
            result = LoginResult.authenticated(auth);
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set("shopsphere:oauth:exchange:" + code,
                mapper.writeValueAsString(result), CODE_TTL);

        // A URL fragment is not sent to the gateway or browser Referer headers.
        String target = UriComponentsBuilder.fromUriString(frontendSuccessUrl)
                .fragment("code=" + code).build().encode().toUriString();
        var session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.sendRedirect(target);
    }
}
