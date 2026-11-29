package com.shopsphere.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.api.AuthDtos.AuthResponse;
import com.shopsphere.user.api.AuthDtos.LoginResult;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.UserRepository;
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
import java.util.Locale;

@Component
public class OAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {
    private static final Duration CODE_TTL = Duration.ofSeconds(60);

    private final UserRepository users;
    private final JwtTokenService tokens;
    private final AdminMfaService adminMfa;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final String frontendSuccessUrl;
    private final SecureRandom random = new SecureRandom();

    public OAuth2LoginSuccessHandler(
            UserRepository users,
            JwtTokenService tokens,
            AdminMfaService adminMfa,
            StringRedisTemplate redis,
            ObjectMapper mapper,
            @Value("${app.oauth2.frontend-success-url}") String frontendSuccessUrl) {
        this.users = users;
        this.tokens = tokens;
        this.adminMfa = adminMfa;
        this.redis = redis;
        this.mapper = mapper;
        this.frontendSuccessUrl = frontendSuccessUrl;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication)
            throws IOException, ServletException {
        if (!(authentication.getPrincipal() instanceof OAuth2User principal)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        Object emailValue = principal.getAttribute("email");
        if (!(emailValue instanceof String email) || email.isBlank()) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        // Email identifiers must be normalized independently of the host JVM's default locale.
        UserAccount user = users.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .filter(UserAccount::isEnabled)
                .filter(UserAccount::isEmailVerified)
                .orElse(null);
        if (user == null) {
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
