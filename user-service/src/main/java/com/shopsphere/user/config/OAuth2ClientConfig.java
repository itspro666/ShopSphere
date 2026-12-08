package com.shopsphere.user.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class OAuth2ClientConfig {
    @Bean
    ClientRegistrationRepository clientRegistrationRepository(
            @Value("${app.oauth2.redirect-base-url}") String redirectBaseUrl,
            @Value("${app.oauth2.google.client-id:}") String googleClientId,
            @Value("${app.oauth2.google.client-secret:}") String googleClientSecret,
            @Value("${app.oauth2.facebook.client-id:}") String facebookClientId,
            @Value("${app.oauth2.facebook.client-secret:}") String facebookClientSecret,
            @Value("${app.oauth2.frontend-success-url}") String frontendSuccessUrl,
            @Value("${app.oauth2.frontend-failure-url}") String frontendFailureUrl,
            @Value("${app.environment:development}") String environment,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secureSessionCookie) {

        validateProductionOAuthTransport(environment, secureSessionCookie,
                redirectBaseUrl, frontendSuccessUrl, frontendFailureUrl);

        Map<String, ClientRegistration> registrations = new LinkedHashMap<>();
        String redirectUri = redirectBaseUrl.replaceAll("/+$", "")
                + "/login/oauth2/code/{registrationId}";

        if (present(googleClientId) && present(googleClientSecret)) {
            registrations.put("google", CommonOAuth2Provider.GOOGLE.getBuilder("google")
                    .clientId(googleClientId.trim())
                    .clientSecret(googleClientSecret.trim())
                    .redirectUri(redirectUri)
                    .scope("openid", "profile", "email")
                    .build());
        }

        if (present(facebookClientId) && present(facebookClientSecret)) {
            registrations.put("facebook", ClientRegistration.withRegistrationId("facebook")
                    .clientId(facebookClientId.trim())
                    .clientSecret(facebookClientSecret.trim())
                    .clientAuthenticationMethod(
                            org.springframework.security.oauth2.core.ClientAuthenticationMethod.CLIENT_SECRET_POST)
                    .authorizationGrantType(
                            org.springframework.security.oauth2.core.AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri(redirectUri)
                    .scope("email", "public_profile")
                    .authorizationUri("https://www.facebook.com/v23.0/dialog/oauth")
                    .tokenUri("https://graph.facebook.com/v23.0/oauth/access_token")
                    .userInfoUri("https://graph.facebook.com/me?fields=id,name,email")
                    .userNameAttributeName("id")
                    .clientName("Facebook")
                    .build());
        }

        // An empty repository keeps the service bootable when OAuth credentials
        // have not yet been configured. The UI reads provider availability.
        return registrations::get;
    }

    static void validateProductionOAuthTransport(String environment, boolean secureSessionCookie,
            String redirectBaseUrl, String frontendSuccessUrl, String frontendFailureUrl) {
        if (!"production".equalsIgnoreCase(environment) && !"prod".equalsIgnoreCase(environment)) return;
        if (!secureSessionCookie) {
            throw new IllegalStateException("Production OAuth requires SESSION_COOKIE_SECURE=true");
        }
        requireHttpsPublicUri(redirectBaseUrl, "OAuth callback base URL");
        URI success = requireHttpsPublicUri(frontendSuccessUrl, "OAuth success URL");
        URI failure = requireHttpsPublicUri(frontendFailureUrl, "OAuth failure URL");
        if (!sameOrigin(success, failure)) {
            throw new IllegalStateException("Production OAuth success and failure URLs must share one frontend origin");
        }
    }

    private static URI requireHttpsPublicUri(String value, String label) {
        final URI uri;
        try {
            uri = URI.create(value);
        } catch (RuntimeException invalid) {
            throw new IllegalStateException(label + " must be a valid HTTPS URL", invalid);
        }
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || host.isBlank()
                || uri.getUserInfo() != null || isLocalHost(host)
                || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalStateException(label + " must use HTTPS and a non-local host");
        }
        return uri;
    }

    private static boolean isLocalHost(String suppliedHost) {
        String host = suppliedHost;
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        host = host.toLowerCase(java.util.Locale.ROOT);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return "localhost".equals(host) || host.endsWith(".localhost")
                || host.startsWith("127.") || "0.0.0.0".equals(host)
                || "::1".equals(host) || "0:0:0:0:0:0:0:1".equals(host)
                || "::".equals(host) || "0:0:0:0:0:0:0:0".equals(host);
    }

    private static boolean sameOrigin(URI left, URI right) {
        int leftPort = left.getPort() == -1 ? 443 : left.getPort();
        int rightPort = right.getPort() == -1 ? 443 : right.getPort();
        return left.getScheme().equalsIgnoreCase(right.getScheme())
                && left.getHost().equalsIgnoreCase(right.getHost())
                && leftPort == rightPort;
    }

    private boolean present(String value) {
        return value != null && !value.isBlank();
    }
}

