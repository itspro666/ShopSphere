package com.shopsphere.user.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.user.service.WhatsAppPhoneVerificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@RestController
@RequestMapping("/api/webhooks/whatsapp")
public class WhatsAppWebhookController {
    private static final int MAX_WEBHOOK_BODY_BYTES = 256 * 1024;
    private static final int MAX_VERIFY_CHALLENGE_LENGTH = 2048;
    private final WhatsAppPhoneVerificationService verification;
    private final ObjectMapper mapper;
    private final String verifyToken;
    private final String appSecret;
    private final String phoneNumberId;

    public WhatsAppWebhookController(
            WhatsAppPhoneVerificationService verification,
            ObjectMapper mapper,
            @Value("${app.whatsapp.webhook-verify-token:}") String verifyToken,
            @Value("${app.whatsapp.app-secret:}") String appSecret,
            @Value("${app.whatsapp.phone-number-id:}") String phoneNumberId) {
        this.verification = verification;
        this.mapper = mapper;
        this.verifyToken = verifyToken;
        this.appSecret = appSecret;
        this.phoneNumberId = phoneNumberId;
    }

    @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> verifyWebhook(
            @RequestParam(name = "hub.mode", required = false) String mode,
            @RequestParam(name = "hub.verify_token", required = false) String suppliedToken,
            @RequestParam(name = "hub.challenge", required = false) String challenge) {
        requireConfigured(verifyToken, "WhatsApp webhook verify token");
        if (!"subscribe".equals(mode) || suppliedToken == null || challenge == null
                || challenge.length() > MAX_VERIFY_CHALLENGE_LENGTH
                || !MessageDigest.isEqual(
                        verifyToken.getBytes(StandardCharsets.UTF_8),
                        suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "WhatsApp webhook verification failed");
        }
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(challenge);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> receive(
            @RequestBody byte[] rawBody,
            @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature) {
        requireConfigured(appSecret, "WhatsApp app secret");
        requireConfigured(phoneNumberId, "WhatsApp phone number ID");
        if (rawBody == null || rawBody.length == 0 || rawBody.length > MAX_WEBHOOK_BODY_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "WhatsApp webhook payload is empty or exceeds the 256 KiB limit");
        }
        if (!validSignature(rawBody, signature)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid WhatsApp webhook signature");
        }

        JsonNode root;
        try {
            root = mapper.readTree(rawBody);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid WhatsApp webhook payload");
        }

        JsonNode entries = root.path("entry");
        if (!entries.isArray()) {
            return ResponseEntity.ok().build();
        }
        for (JsonNode entry : entries) {
            JsonNode changes = entry.path("changes");
            if (!changes.isArray()) continue;
            for (JsonNode change : changes) {
                JsonNode value = change.path("value");
                String receivedPhoneNumberId = value.path("metadata")
                        .path("phone_number_id").asText("");
                if (!phoneNumberId.equals(receivedPhoneNumberId)) continue;

                JsonNode messages = value.path("messages");
                if (!messages.isArray()) continue;
                for (JsonNode message : messages) {
                    if (!"text".equals(message.path("type").asText())) continue;
                    String sender = message.path("from").asText("");
                    String body = message.path("text").path("body").asText("");
                    verification.acceptIncomingMessage(sender, body);
                }
            }
        }
        return ResponseEntity.ok().build();
    }

    private boolean validSignature(byte[] body, String supplied) {
        if (supplied == null || supplied.length() != 71 || !supplied.startsWith("sha256=")) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(body);
            byte[] actual = HexFormat.of().parseHex(supplied.substring("sha256=".length()));
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception ex) {
            return false;
        }
    }

    private static void requireConfigured(String value, String setting) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    setting + " is not configured");
        }
    }
}
