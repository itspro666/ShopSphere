package com.shopsphere.common.security;

import java.util.Set;

public record JwtPrincipal(
        String userId,
        String email,
        boolean phoneVerified,
        Set<String> roles,
        boolean adminMfaAuthenticated
) {
    /**
     * Retains source compatibility for code constructing a principal in tests or adapters.
     * A principal created without an explicit MFA assertion is never administrator-authenticated.
     */
    public JwtPrincipal(String userId, String email, boolean phoneVerified, Set<String> roles) {
        this(userId, email, phoneVerified, roles, false);
    }
}
