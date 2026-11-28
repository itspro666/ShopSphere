package com.shopsphere.common.security;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {

    private CurrentUser() { }
    public static JwtPrincipal require() {

        Authentication a = SecurityContextHolder.getContext().getAuthentication();

        if (a == null || !(a.getPrincipal() instanceof JwtPrincipal p)) throw new IllegalStateException("Authenticated user required");
        return p;
    }
}


