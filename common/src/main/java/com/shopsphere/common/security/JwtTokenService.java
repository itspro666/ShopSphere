package com.shopsphere.common.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;

@Component
public class JwtTokenService {
    private static final String TOKEN_VERSION_KEY_PREFIX = "shopsphere:security:token-version:";

    private final SecretKey key;
    private final String issuer;
    private final long expirySeconds;
    private final StringRedisTemplate redis;

    public JwtTokenService(@Value("${app.jwt.secret}") String base64Secret,
                           @Value("${app.jwt.issuer:shopsphere}") String issuer,
                           @Value("${app.jwt.expiry-seconds:900}") long expirySeconds,
                           StringRedisTemplate redis) {
        byte[] decoded = Decoders.BASE64.decode(base64Secret);
        if (decoded.length < 32) throw new IllegalArgumentException("JWT secret must decode to at least 32 bytes");
        this.key = Keys.hmacShaKeyFor(decoded);
        this.issuer = issuer;
        this.expirySeconds = expirySeconds;
        this.redis = redis;
    }

    public String issue(String userId, String email, boolean phoneVerified, List<String> roles) {
        Instant now = Instant.now();
        long tokenVersion = currentTokenVersion(userId);
        return Jwts.builder().issuer(issuer).subject(email).claim("uid", userId)
                .claim("phoneVerified", phoneVerified).claim("roles", roles)
                .claim("ver", tokenVersion)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(expirySeconds)))
                .signWith(key).compact();
    }

    /**
     * Invalidates every access token previously issued to this user.
     * Redis is shared by the services that validate the common JWT contract.
     * This operation intentionally fails closed if the revocation store is unavailable.
     */
    public void revokeAllSessions(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("User ID is required to revoke sessions");
        }
        Long newVersion = redis.opsForValue().increment(versionKey(userId));
        if (newVersion == null || newVersion < 1L) {
            throw new IllegalStateException("Session revocation could not be confirmed by Redis");
        }
    }

    public long getExpirySeconds() {
        return expirySeconds;
    }

    public JwtPrincipal verify(String token) {
        var claims = Jwts.parser().verifyWith(key).requireIssuer(issuer).build()
                .parseSignedClaims(token).getPayload();
        String userId = String.valueOf(claims.get("uid"));
        Object versionClaim = claims.get("ver");
        long tokenVersion = versionClaim instanceof Number number ? number.longValue() : 0L;
        if (tokenVersion != currentTokenVersion(userId)) {
            throw new IllegalArgumentException("Access token has been revoked");
        }

        Object roleClaim = claims.get("roles");
        java.util.Set<String> roles = new java.util.HashSet<>();
        if (roleClaim instanceof List<?> list) {
            for (Object item : list) roles.add(String.valueOf(item));
        }
        return new JwtPrincipal(userId, claims.getSubject(),
                Boolean.TRUE.equals(claims.get("phoneVerified")), roles);
    }

    private long currentTokenVersion(String userId) {
        String value = redis.opsForValue().get(versionKey(userId));
        return value == null ? 0L : Long.parseLong(value);
    }

    private String versionKey(String userId) {
        return TOKEN_VERSION_KEY_PREFIX + userId;
    }
}
