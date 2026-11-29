package com.shopsphere.user.service;

import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.user.api.AuthDtos.WhatsAppPhoneStatus;
import com.shopsphere.user.api.AuthDtos.WhatsAppVerificationStart;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

@Service
public class WhatsAppPhoneVerificationService {
    private static final Duration CHALLENGE_TTL = Duration.ofMinutes(5);
    private static final Duration REQUEST_COOLDOWN = Duration.ofSeconds(60);
    private static final String CHALLENGE_PREFIX = "shopsphere:phone:whatsapp:challenge:";
    private static final String COOLDOWN_PREFIX = "shopsphere:phone:whatsapp:cooldown:";
    private static final DefaultRedisScript<String> CONSUME_CHALLENGE = new DefaultRedisScript<>(
            "local value = redis.call('GET', KEYS[1]); "
                    + "if not value then return nil end; "
                    + "local suffix = '|' .. ARGV[1]; "
                    + "if string.sub(value, -string.len(suffix)) ~= suffix then return nil end; "
                    + "redis.call('DEL', KEYS[1]); return value",
            String.class
    );

    private final UserRepository users;
    private final StringRedisTemplate redis;
    private final String businessPhone;
    private final SecureRandom random = new SecureRandom();

    public WhatsAppPhoneVerificationService(
            UserRepository users,
            StringRedisTemplate redis,
            @Value("${app.whatsapp.business-phone:}") String businessPhone) {
        this.users = users;
        this.redis = redis;
        this.businessPhone = digitsOnly(businessPhone);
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
        if (users.existsByPhoneAndIdNot(phone, user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This phone number is already associated with another account");
        }

        Boolean allowed = redis.opsForValue().setIfAbsent(
                COOLDOWN_PREFIX + user.getId(), "1", REQUEST_COOLDOWN);
        if (!Boolean.TRUE.equals(allowed)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Please wait 60 seconds before starting another WhatsApp verification");
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(CHALLENGE_PREFIX + challenge,
                user.getId() + "|" + phone, CHALLENGE_TTL);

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
        return new WhatsAppPhoneStatus(user.getPhone(), user.isPhoneVerified());
    }

    @Transactional
    public void acceptIncomingMessage(String sender, String message) {
        if (sender == null || message == null) {
            return;
        }

        String normalizedSender = normalizeMetaSender(sender);
        String trimmed = message.trim();
        if (!trimmed.matches("(?i)^VERIFY\\s+[A-Za-z0-9_-]{40,64}$")) {
            return;
        }

        String challenge = trimmed.replaceFirst("(?i)^VERIFY\\s+", "");
        String stored = redis.execute(CONSUME_CHALLENGE,
                List.of(CHALLENGE_PREFIX + challenge), normalizedSender);
        if (stored == null) {
            return;
        }

        String[] parts = stored.split("\\|", 2);
        if (parts.length != 2 || !parts[1].equals(normalizedSender)) {
            return;
        }

        UserAccount user = users.findByIdForUpdate(parts[0]).orElse(null);
        if (user == null || !parts[1].equals(user.getPhone()) || user.isPhoneVerified()) {
            return;
        }
        user.verifyPhone();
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
        if (!digits.matches("[1-9]\\d{7,14}")) {
            return "";
        }
        return "+" + digits;
    }

    private static String digitsOnly(String value) {
        if (value == null) return "";
        return value.replaceAll("[^0-9]", "");
    }
}
