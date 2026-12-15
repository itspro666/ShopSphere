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
     * Backward-compatible constructor for existing callers that do not
     * carry administrator MFA assurance.
     */
    public JwtPrincipal(
            String userId,
            String email,
            boolean phoneVerified,
            Set<String> roles
    ) {
        this(userId, email, phoneVerified, roles, false);
    }
}
