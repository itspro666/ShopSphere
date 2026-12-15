package com.shopsphere.common.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
public class JwtTokenService {

    private static final String TOKEN_VERSION_KEY_PREFIX =
            "shopsphere:security:token-version:";

    private final SecretKey key;
    private final String issuer;
    private final long expirySeconds;
    private final StringRedisTemplate redis;

    public JwtTokenService(
            @Value("${app.jwt.secret}") String base64Secret,
            @Value("${app.jwt.issuer:shopsphere}") String issuer,
            @Value("${app.jwt.expiry-seconds:900}") long expirySeconds,
            StringRedisTemplate redis
    ) {

        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalArgumentException("JWT secret is required");
        }

        // Decode URL-safe Base64 JWT secret.
        byte[] decoded = Decoders.BASE64URL.decode(base64Secret);

        if (decoded.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret must decode to at least 32 bytes"
            );
        }

        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException("JWT issuer is required");
        }

        if (expirySeconds < 1) {
            throw new IllegalArgumentException("JWT expiry must be positive");
        }

        this.key = Keys.hmacShaKeyFor(decoded);
        this.issuer = issuer;
        this.expirySeconds = expirySeconds;
        this.redis = redis;
    }

    /**
     * Issues a token without administrator MFA assurance.
     * This is the default path for customer sessions.
     */
    public String issue(
            String userId,
            String email,
            boolean phoneVerified,
            List<String> roles
    ) {
        return issue(userId, email, phoneVerified, roles, false);
    }

    /**
     * Issues a token with explicit administrator MFA assurance.
     * Callers must only pass true after successful TOTP
     * or one-time recovery-code verification.
     */
    public String issue(
            String userId,
            String email,
            boolean phoneVerified,
            List<String> roles,
            boolean adminMfaAuthenticated
    ) {

        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("JWT user ID is required");
        }

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("JWT subject is required");
        }

        if (roles == null || roles.isEmpty()
                || roles.stream().anyMatch(
                        role -> role == null || role.isBlank()
                )) {
            throw new IllegalArgumentException(
                    "At least one valid JWT role is required"
            );
        }

        if (adminMfaAuthenticated && !roles.contains("ADMIN")) {
            throw new IllegalArgumentException(
                    "MFA administrator assurance requires the ADMIN role"
            );
        }

        Instant now = Instant.now();

        long tokenVersion = currentTokenVersion(userId);

        return Jwts.builder()
                .issuer(issuer)
                .subject(email)
                .claim("uid", userId)
                .claim("phoneVerified", phoneVerified)
                .claim("roles", List.copyOf(roles))
                .claim("adminMfa", adminMfaAuthenticated)
                .claim("ver", tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expirySeconds)))
                .signWith(key)
                .compact();
    }

    /**
     * Invalidates every previously issued access token for this user.
     * Fails closed if Redis cannot confirm the revocation.
     */
    public void revokeAllSessions(String userId) {

        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException(
                    "User ID is required to revoke sessions"
            );
        }

        Long newVersion = redis.opsForValue()
                .increment(versionKey(userId));

        if (newVersion == null || newVersion < 1L) {
            throw new IllegalStateException(
                    "Session revocation could not be confirmed by Redis"
            );
        }
    }

    public long getExpirySeconds() {
        return expirySeconds;
    }

    /**
     * Validates JWT signature, issuer, identity claims,
     * token version, roles, and administrator MFA assurance.
     */
    public JwtPrincipal verify(String token) {

        var claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String userId = claims.get("uid", String.class);
        String email = claims.getSubject();

        Object versionClaim = claims.get("ver");
        Object phoneVerifiedClaim = claims.get("phoneVerified");
        Object adminMfaClaim = claims.get("adminMfa");
        Object roleClaim = claims.get("roles");

        if (userId == null || userId.isBlank()
                || email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                    "Access token is missing its identity claims"
            );
        }

        if (!(versionClaim instanceof Number versionNumber)) {
            throw new IllegalArgumentException(
                    "Access token has an invalid token version"
            );
        }

        final long tokenVersion;
        try {
            // Reject fractional, overflowing, NaN, and otherwise non-integral JSON numbers.
            tokenVersion = new BigDecimal(versionNumber.toString()).longValueExact();
        } catch (NumberFormatException | ArithmeticException invalidVersion) {
            throw new IllegalArgumentException(
                    "Access token has an invalid token version",
                    invalidVersion
            );
        }
        if (tokenVersion < 0L) {
            throw new IllegalArgumentException(
                    "Access token has an invalid token version"
            );
        }

        Date issuedAt = claims.getIssuedAt();
        Date expiration = claims.getExpiration();
        if (issuedAt == null || expiration == null || !expiration.after(issuedAt)) {
            throw new IllegalArgumentException(
                    "Access token is missing valid issuance or expiry timestamps"
            );
        }

        if (!(phoneVerifiedClaim instanceof Boolean phoneVerified)) {
            throw new IllegalArgumentException(
                    "Access token has an invalid phone-verification claim"
            );
        }

        // Missing claims in pre-MFA tokens are deliberately false.
        if (adminMfaClaim != null
                && !(adminMfaClaim instanceof Boolean)) {
            throw new IllegalArgumentException(
                    "Access token has an invalid administrator MFA claim"
            );
        }

        if (!(roleClaim instanceof List<?> roleList)
                || roleList.isEmpty()
                || roleList.stream().anyMatch(
                        role -> !(role instanceof String value)
                                || value.isBlank()
                )) {
            throw new IllegalArgumentException(
                    "Access token has invalid role claims"
            );
        }

        if (tokenVersion != currentTokenVersion(userId)) {
            throw new IllegalArgumentException(
                    "Access token has been revoked"
            );
        }

        Set<String> roles = new HashSet<>();

        for (Object role : roleList) {
            roles.add((String) role);
        }

        boolean adminMfaAuthenticated =
                Boolean.TRUE.equals(adminMfaClaim);

        if (adminMfaAuthenticated && !roles.contains("ADMIN")) {
            throw new IllegalArgumentException(
                    "Access token has inconsistent administrator MFA assurance"
            );
        }

        // Expose effective roles to every service.
        // ADMIN is unavailable without successful MFA.
        if (!adminMfaAuthenticated) {
            roles.remove("ADMIN");
        }

        return new JwtPrincipal(
                userId,
                email,
                phoneVerified,
                roles,
                adminMfaAuthenticated
        );
    }

    /**
     * Reads the user's current token version from Redis.
     */
    private long currentTokenVersion(String userId) {

        String value = redis.opsForValue().get(versionKey(userId));

        if (value == null) {
            return 0L;
        }

        try {
            long version = Long.parseLong(value);

            if (version < 0L) {
                throw new NumberFormatException(
                        "Negative token version"
                );
            }

            return version;

        } catch (NumberFormatException invalidVersion) {
            throw new IllegalStateException(
                    "Session version store contains an invalid value",
                    invalidVersion
            );
        }
    }

    private String versionKey(String userId) {
        return TOKEN_VERSION_KEY_PREFIX + userId;
    }
}
