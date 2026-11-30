package com.shopsphere.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class AdminMfaSecretCryptography {
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final String configuredKey;
    private final SecureRandom random = new SecureRandom();

    public AdminMfaSecretCryptography(
            @Value("${app.admin-mfa.encryption-key:}") String configuredKey,
            @Value("${app.environment:development}") String environment) {
        this.configuredKey = configuredKey == null ? "" : configuredKey.trim();
        if ("production".equalsIgnoreCase(environment) || "prod".equalsIgnoreCase(environment)) {
            // Production must not start in a state where an administrator can be locked out
            // by a missing or malformed at-rest encryption key.
            requireKey();
        }
    }

    public EncryptedSecret encrypt(String userId, String purpose, String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            throw new IllegalArgumentException("An MFA secret is required");
        }
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(requireKey(), "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad(userId, purpose));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return new EncryptedSecret(Base64.getEncoder().encodeToString(encrypted),
                    Base64.getEncoder().encodeToString(nonce));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to encrypt administrator MFA secret", exception);
        }
    }

    public String decrypt(String userId, String purpose, String ciphertext, String encodedNonce) {
        if (ciphertext == null || encodedNonce == null) {
            throw new IllegalStateException("Administrator MFA secret is unavailable");
        }
        try {
            byte[] encrypted = Base64.getDecoder().decode(ciphertext);
            byte[] nonce = Base64.getDecoder().decode(encodedNonce);
            if (nonce.length != NONCE_BYTES) {
                throw new IllegalStateException("Administrator MFA nonce has an invalid length");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(requireKey(), "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad(userId, purpose));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Unable to decrypt administrator MFA secret", exception);
        }
    }

    private byte[] requireKey() {
        if (configuredKey.isBlank()) {
            throw new IllegalStateException("ADMIN_MFA_ENCRYPTION_KEY must be configured before administrator MFA can be used");
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(configuredKey);
            if (decoded.length != 32) {
                throw new IllegalStateException("ADMIN_MFA_ENCRYPTION_KEY must be Base64-encoded 32-byte key material");
            }
            return decoded;
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("ADMIN_MFA_ENCRYPTION_KEY must be valid Base64 key material", exception);
        }
    }

    private byte[] aad(String userId, String purpose) {
        if (userId == null || userId.isBlank() || purpose == null || purpose.isBlank()) {
            throw new IllegalArgumentException("MFA encryption context is required");
        }
        return ("ShopSphere|admin-mfa|" + userId + "|" + purpose).getBytes(StandardCharsets.UTF_8);
    }

    public record EncryptedSecret(String ciphertext, String nonce) { }
}
