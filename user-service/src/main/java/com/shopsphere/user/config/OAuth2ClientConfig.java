package com.shopsphere.user.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;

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
            @Value("${app.oauth2.facebook.client-secret:}") String facebookClientSecret) {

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

    private boolean present(String value) {
        return value != null && !value.isBlank();
    }
}

