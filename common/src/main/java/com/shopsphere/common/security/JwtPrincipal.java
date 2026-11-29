package com.shopsphere.common.security;

import java.util.HashSet;
import java.util.Set;

public record JwtPrincipal(
        String userId,
        String email,
        boolean phoneVerified,
        Set<String> roles,
        boolean adminMfaAuthenticated
) {
    public JwtPrincipal {
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        if (adminMfaAuthenticated && !roles.contains("ADMIN")) {
            throw new IllegalArgumentException("MFA administrator principal must contain ADMIN");
        }
        if (!adminMfaAuthenticated && roles.contains("ADMIN")) {
            Set<String> effectiveRoles = new HashSet<>(roles);
            effectiveRoles.remove("ADMIN");
            roles = Set.copyOf(effectiveRoles);
        }
    }

    /**
     * Retains source compatibility for code constructing a principal in tests or adapters.
     * A principal created without an explicit MFA assertion is never administrator-authenticated.
     */
    public JwtPrincipal(String userId, String email, boolean phoneVerified, Set<String> roles) {
        this(userId, email, phoneVerified, roles, false);
    }
}
