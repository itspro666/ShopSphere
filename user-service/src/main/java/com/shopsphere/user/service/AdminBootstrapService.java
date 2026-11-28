package com.shopsphere.user.service;

import com.shopsphere.user.domain.AdminBootstrapState;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.AdminBootstrapStateRepository;
import com.shopsphere.user.repo.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class AdminBootstrapService {

    private static final int BOOTSTRAP_STATE_ID = 1;
    private static final int MIN_TOKEN_LENGTH = 32;

    private final UserRepository users;
    private final AdminBootstrapStateRepository bootstrapStates;

    public AdminBootstrapService(UserRepository users,
                                 AdminBootstrapStateRepository bootstrapStates) {
        this.users = users;
        this.bootstrapStates = bootstrapStates;
    }

    @Transactional
    public void provisionInitialAdmin(String email, String oneTimeToken, String expectedTokenSha256) {
        String normalizedEmail = normalizeEmail(email);
        verifyOneTimeToken(oneTimeToken, expectedTokenSha256);

        AdminBootstrapState state = bootstrapStates.findByIdForUpdate(BOOTSTRAP_STATE_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Admin bootstrap state is missing; verify the user-service Flyway migrations"));

        if (state.isCompleted()) {
            throw new IllegalStateException("Initial admin provisioning has already been consumed");
        }

        UserAccount user = users.findByEmailForUpdate(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No account exists for the configured admin email; register and verify the account first"));

        user.promoteToAdmin();
        state.completeFor(user, Instant.now());
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalStateException("ADMIN_BOOTSTRAP_EMAIL must be configured");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void verifyOneTimeToken(String token, String expectedSha256) {
        if (token == null || token.length() < MIN_TOKEN_LENGTH || token.length() > 256) {
            throw new IllegalStateException("A one-time bootstrap token of at least 32 characters is required");
        }
        if (expectedSha256 == null || !expectedSha256.matches("(?i)[0-9a-f]{64}")) {
            throw new IllegalStateException("ADMIN_BOOTSTRAP_TOKEN_SHA256 must be a 64-character SHA-256 hex digest");
        }

        try {
            byte[] expected = HexFormat.of().parseHex(expectedSha256);
            byte[] actual = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            if (!MessageDigest.isEqual(expected, actual)) {
                throw new IllegalStateException("Admin bootstrap token verification failed");
            }
        } catch (NoSuchAlgorithmException | IllegalArgumentException exception) {
            throw new IllegalStateException("Admin bootstrap token verification failed", exception);
        }
    }
}
