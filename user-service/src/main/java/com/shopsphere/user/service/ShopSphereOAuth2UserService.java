package com.shopsphere.user.service;

import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

@Service
public class ShopSphereOAuth2UserService extends DefaultOAuth2UserService {
    private final SocialAccountService accounts;

    public ShopSphereOAuth2UserService(SocialAccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) throws OAuth2AuthenticationException {
        OAuth2User user = super.loadUser(request);
        String provider = request.getClientRegistration().getRegistrationId();
        var attributes = user.getAttributes();

        String subject = string(attributes.get("id"));
        String email = string(attributes.get("email"));
        String name = string(attributes.get("name"));

        // Meta's Graph API only returns the email field when the email permission
        // is granted and the account has an email address available to the app.
        // Google OIDC is handled by ShopSphereOidcUserService with its explicit
        // email_verified claim.
        boolean emailVerified = "facebook".equalsIgnoreCase(provider)
                && email != null && !email.isBlank();

        accounts.resolve(provider, subject, name, email, emailVerified);
        return user;
    }

    private String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
