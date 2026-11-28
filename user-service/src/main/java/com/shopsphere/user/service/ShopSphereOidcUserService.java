package com.shopsphere.user.service;

import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

@Service
public class ShopSphereOidcUserService extends OidcUserService {
    private final SocialAccountService accounts;

    public ShopSphereOidcUserService(SocialAccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
        OidcUser user = super.loadUser(request);
        String provider = request.getClientRegistration().getRegistrationId();
        accounts.resolve(
                provider,
                user.getSubject(),
                user.getFullName(),
                user.getEmail(),
                Boolean.TRUE.equals(user.getEmailVerified())
        );
        return user;
    }
}
