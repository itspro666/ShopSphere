package com.shopsphere.user.api;

public record UserProfileResponse(
        String id,
        String name,
        String email,
        String phone,
        boolean emailVerified,
        boolean phoneVerified,
        String role
) {
}