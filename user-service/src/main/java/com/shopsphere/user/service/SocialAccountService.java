package com.shopsphere.user.service;

import com.shopsphere.user.domain.SocialAccount;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.SocialAccountRepository;
import com.shopsphere.user.repo.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.UUID;

@Service
public class SocialAccountService {
    private final SocialAccountRepository socialAccounts;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();

    public SocialAccountService(SocialAccountRepository socialAccounts,
                                UserRepository users,
                                PasswordEncoder passwordEncoder) {
        this.socialAccounts = socialAccounts;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserAccount resolve(String provider, String subject, String name,
                               String email, boolean providerEmailVerified) {
        String normalizedProvider = provider.toUpperCase(Locale.ROOT);
        if (subject == null || subject.isBlank()) {
            throw oauthError("The identity provider did not return a stable account identifier.");
        }

        var linked = socialAccounts.findByProviderAndProviderSubject(normalizedProvider, subject);
        if (linked.isPresent()) {
            return users.findById(linked.get().getUserId())
                    .orElseThrow(() -> oauthError("The linked ShopSphere account no longer exists."));
        }

        if (email == null || email.isBlank() || !providerEmailVerified) {
            throw oauthError("This provider did not supply a verified email address. Use email registration instead.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (normalizedEmail.length() > 190 || !normalizedEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw oauthError("The identity provider returned an invalid email address.");
        }
        UserAccount account = users.findByEmail(normalizedEmail).orElseGet(() -> {
            byte[] bytes = new byte[48];
            random.nextBytes(bytes);
            String generatedPassword = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            String safeName = name == null || name.isBlank()
                    ? normalizedEmail.substring(0, normalizedEmail.indexOf('@'))
                    : name.trim();
            return users.save(new UserAccount(
                    UUID.randomUUID().toString(),
                    safeName.length() > 120 ? safeName.substring(0, 120) : safeName,
                    normalizedEmail,
                    passwordEncoder.encode(generatedPassword),
                    null
            ));
        });

        // Never link a social identity to an unverified local account.
        if (!account.isEmailVerified() || !account.isEnabled()) {
            throw oauthError("Verify your ShopSphere email account before linking this provider.");
        }

        socialAccounts.save(new SocialAccount(
                UUID.randomUUID().toString(),
                normalizedProvider,
                subject,
                account.getId(),
                normalizedEmail
        ));
        return account;
    }

    private OAuth2AuthenticationException oauthError(String message) {
        return new OAuth2AuthenticationException(new OAuth2Error("shopsphere_oauth_error"), message);
    }
}
