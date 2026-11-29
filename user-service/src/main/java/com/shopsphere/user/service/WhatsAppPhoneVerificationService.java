package com.shopsphere.user.service;

import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.api.AuthDtos.AuthResponse;
import com.shopsphere.user.api.AuthDtos.WhatsAppPhoneStatus;
import com.shopsphere.user.api.AuthDtos.WhatsAppVerificationStart;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
public class WhatsAppPhoneVerificationService {
    private static final Duration CHALLENGE_TTL = Duration.ofMinutes(5);
    private static final Duration REQUEST_COOLDOWN = Duration.ofSeconds(60);
    private static final String COOLDOWN_PREFIX = "shopsphere:phone:whatsapp:cooldown:";

    private final UserRepository users;
    private final StringRedisTemplate redis;
    private final JdbcTemplate jdbcTemplate;
    private final JwtTokenService tokens;
    private final String businessPhone;
    private final SecureRandom random = new SecureRandom();

    public WhatsAppPhoneVerificationService(
            UserRepository users,
            StringRedisTemplate redis,
            JdbcTemplate jdbcTemplate,
            JwtTokenService tokens,
            @Value("${app.whatsapp.business-phone:}") String configuredBusinessPhone) {
        this.users = users;
        this.redis = redis;
        String digits = digitsOnly(configuredBusinessPhone);
        this.businessPhone = digits.matches("[1-9]\\d{7,14}") ? digits : "";
        this.jdbcTemplate = jdbcTemplate;
        this.tokens = tokens;
    }

    @Transactional
    public WhatsAppVerificationStart start(String requestedPhone) {
        var principal = CurrentUser.require();
        UserAccount user = users.findByIdForUpdate(principal.userId()).orElseThrow();
        String phone = normalizeE164(requestedPhone);

        if (businessPhone.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "WhatsApp phone verification is not configured yet");
        }
        if (user.isPhoneVerified() && phone.equals(user.getPhone())) {
            return new WhatsAppVerificationStart(true, phone, null, 0,
                    "This phone number is already verified.");
        }
        Integer duplicatePhoneCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM users
                WHERE REGEXP_REPLACE(phone, '[^0-9]', '') = ?
                  AND id <> ?
                """, Integer.class, digitsOnly(phone), user.getId());
        if (duplicatePhoneCount != null && duplicatePhoneCount > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This phone number is already associated with another account");
        }

        Boolean allowed = redis.opsForValue().setIfAbsent(
                COOLDOWN_PREFIX + user.getId(), "1", REQUEST_COOLDOWN);
        if (!Boolean.TRUE.equals(allowed)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Please wait 60 seconds before starting another WhatsApp verification");
        }

        // Keep the challenge table bounded without running a separate cleanup worker.
        jdbcTemplate.update("""
                DELETE FROM whatsapp_phone_verification_challenges
                WHERE expires_at < CURRENT_TIMESTAMP(6) - INTERVAL 1 DAY
                """);

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String challengeHash = sha256(challenge);
        Instant expiresAt = Instant.now().plus(CHALLENGE_TTL);
        jdbcTemplate.update("""
                INSERT INTO whatsapp_phone_verification_challenges
                    (challenge_hash, user_id, phone, expires_at, created_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP(6))
                """, challengeHash, user.getId(), phone,
                java.sql.Timestamp.from(expiresAt));

        user.setPhone(phone);
        String whatsappUrl = UriComponentsBuilder
                .fromUriString("https://wa.me/" + businessPhone)
                .queryParam("text", "VERIFY " + challenge)
                .build()
                .encode()
                .toUriString();

        return new WhatsAppVerificationStart(false, phone, whatsappUrl,
                CHALLENGE_TTL.toSeconds(),
                "Open WhatsApp and send the pre-filled verification message within 5 minutes.");
    }

    @Transactional(readOnly = true)
    public WhatsAppPhoneStatus status() {
        var principal = CurrentUser.require();
        UserAccount user = users.findById(principal.userId()).orElseThrow();
        AuthResponse refreshedAuth = null;
        if (user.isPhoneVerified()) {
            var principal = CurrentUser.require();
            if ("ADMIN".equals(user.getRole()) && !principal.adminMfaAuthenticated()) {
                throw new IllegalStateException("Administrator sessions require completed MFA");
            }
            String accessToken = tokens.issue(user.getId(), user.getEmail(),
                    true, List.of(user.getRole()), principal.adminMfaAuthenticated());
            refreshedAuth = new AuthResponse(accessToken, "Bearer", tokens.getExpirySeconds(),
                    user.getId(), user.getEmail(), true, user.getRole());
        }
        return new WhatsAppPhoneStatus(user.getPhone(), user.isPhoneVerified(), refreshedAuth);
    }

    @Transactional
    public void acceptIncomingMessage(String sender, String message) {
        if (sender == null || message == null) return;

        String normalizedSender = normalizeMetaSender(sender);
        String trimmed = message.trim();
        if (!trimmed.matches("(?i)^VERIFY\\s+[A-Za-z0-9_-]{40,64}$")) return;

        String challenge = trimmed.replaceFirst("(?i)^VERIFY\\s+", "");
        String challengeHash = sha256(challenge);
        var challengeRows = jdbcTemplate.query("""
                SELECT user_id, phone, expires_at, consumed_at
                FROM whatsapp_phone_verification_challenges
                WHERE challenge_hash = ?
                FOR UPDATE
                """, (rs, rowNum) -> new ChallengeRecord(
                rs.getString("user_id"),
                rs.getString("phone"),
                rs.getTimestamp("expires_at").toInstant(),
                rs.getTimestamp("consumed_at") == null
                        ? null : rs.getTimestamp("consumed_at").toInstant()
        ), challengeHash);

        if (challengeRows.isEmpty()) return;
        ChallengeRecord record = challengeRows.get(0);
        if (record.consumedAt() != null || !record.expiresAt().isAfter(Instant.now())
                || !record.phone().equals(normalizedSender)) {
            return;
        }

        UserAccount user = users.findByIdForUpdate(record.userId()).orElse(null);
        if (user == null || !record.phone().equals(user.getPhone())) return;

        jdbcTemplate.update("""
                UPDATE whatsapp_phone_verification_challenges
                SET consumed_at = CURRENT_TIMESTAMP(6)
                WHERE challenge_hash = ? AND consumed_at IS NULL
                """, challengeHash);
        if (!user.isPhoneVerified()) {
            user.verifyPhone();
        }
    }

    private static String normalizeE164(String value) {
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phone number is required");
        }
        String phone = value.trim();
        if (!phone.matches("^\\+[1-9]\\d{7,14}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter the phone number in international format, for example +919876543210");
        }
        return phone;
    }

    private static String normalizeMetaSender(String value) {
        String digits = digitsOnly(value);
        if (!digits.matches("[1-9]\\d{7,14}")) return "";
        return "+" + digits;
    }

    private static String digitsOnly(String value) {
        if (value == null) return "";
        return value.replaceAll("[^0-9]", "");
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private record ChallengeRecord(String userId, String phone, Instant expiresAt, Instant consumedAt) {}
}
