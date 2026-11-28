package com.shopsphere.common.security;
import java.util.Set;
public record JwtPrincipal(String userId, String email, boolean phoneVerified, Set<String> roles) { }
