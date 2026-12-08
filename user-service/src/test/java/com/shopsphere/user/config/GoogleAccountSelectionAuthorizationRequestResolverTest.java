package com.shopsphere.user.config;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoogleAccountSelectionAuthorizationRequestResolverTest {
    @Test
    void addsSelectAccountPromptForGoogle() {
        GoogleAccountSelectionAuthorizationRequestResolver resolver =
                new GoogleAccountSelectionAuthorizationRequestResolver(registrations());

        OAuth2AuthorizationRequest request = resolver.resolve(
                authorizationRequest("/oauth2/authorization/google"), "google");

        assertNotNull(request);
        assertEquals("select_account", request.getAdditionalParameters().get("prompt"));
    }

    @Test
    void preservesOtherProviderParameters() {
        GoogleAccountSelectionAuthorizationRequestResolver resolver =
                new GoogleAccountSelectionAuthorizationRequestResolver(registrations());

        OAuth2AuthorizationRequest request = resolver.resolve(
                authorizationRequest("/oauth2/authorization/facebook"), "facebook");

        assertNotNull(request);
        assertFalse(request.getAdditionalParameters().containsKey("prompt"));
    }

    @Test
    void returnsNullWhenAuthorizationRequestCannotBeResolved() {
        ClientRegistrationRepository registrations = registrationId -> null;
        GoogleAccountSelectionAuthorizationRequestResolver resolver =
                new GoogleAccountSelectionAuthorizationRequestResolver(registrations);

        assertNull(resolver.resolve(authorizationRequest("/oauth2/authorization/google"), "google"));
    }

    private static MockHttpServletRequest authorizationRequest(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        return request;
    }

    private static ClientRegistrationRepository registrations() {
        ClientRegistration google = ClientRegistration.withRegistrationId("google")
                .clientId("client-id")
                .clientSecret("client-secret")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "email", "profile")
                .authorizationGrantType(org.springframework.security.oauth2.core
                        .AuthorizationGrantType.AUTHORIZATION_CODE)
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .userNameAttributeName("sub")
                .build();
        ClientRegistration facebook = ClientRegistration.withRegistrationId("facebook")
                .clientId("client-id")
                .clientSecret("client-secret")
                .authorizationUri("https://www.facebook.com/v20.0/dialog/oauth")
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("email")
                .authorizationGrantType(org.springframework.security.oauth2.core
                        .AuthorizationGrantType.AUTHORIZATION_CODE)
                .tokenUri("https://graph.facebook.com/oauth/access_token")
                .userInfoUri("https://graph.facebook.com/me")
                .userNameAttributeName("id")
                .build();
        return registrationId -> switch (registrationId) {
            case "google" -> google;
            case "facebook" -> facebook;
            default -> null;
        };
    }
}
