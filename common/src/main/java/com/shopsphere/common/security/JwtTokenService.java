package com.shopsphere.common.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenService {
    private final SecretKey key;
    private final String issuer;
    private final long expirySeconds;

    public JwtTokenService(@Value("${app.jwt.secret}") String base64Secret,
                           @Value("${app.jwt.issuer:shopsphere}") String issuer,
                           @Value("${app.jwt.expiry-seconds:900}") long expirySeconds) {
        byte[] decoded = Decoders.BASE64.decode(base64Secret);
        if (decoded.length < 32) throw new IllegalArgumentException("JWT secret must decode to at least 32 bytes");
        this.key = Keys.hmacShaKeyFor(decoded);
        this.issuer = issuer;
        this.expirySeconds = expirySeconds;
    }

    public String issue(String userId, String email, boolean phoneVerified, List<String> roles) {
        Instant now = Instant.now();
        return Jwts.builder().issuer(issuer).subject(email).claim("uid", userId)
                .claim("phoneVerified", phoneVerified).claim("roles", roles)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(expirySeconds)))
                .signWith(key).compact();
    }



    public long getExpirySeconds() {
        return expirySeconds;
    }

    public JwtPrincipal verify(String token) {
        var claims = Jwts.parser().verifyWith(key).requireIssuer(issuer).build().parseSignedClaims(token).getPayload();
        Object roleClaim = claims.get("roles");
        java.util.Set<String> roles = new java.util.HashSet<>();
        if (roleClaim instanceof List<?> list) for (Object item : list) roles.add(String.valueOf(item));
        return new JwtPrincipal(String.valueOf(claims.get("uid")), claims.getSubject(),
                Boolean.TRUE.equals(claims.get("phoneVerified")), roles);
    }
}
