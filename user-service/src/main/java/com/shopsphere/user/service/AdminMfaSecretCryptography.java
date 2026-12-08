package com.shopsphere.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class AdminMfaSecretCryptography {
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final Map<Integer, byte[]> keys;
    private final int activeKeyVersion;
    private final SecureRandom random = new SecureRandom();

    public AdminMfaSecretCryptography(String legacyKey, String environment) {
        this(legacyKey == null || legacyKey.isBlank() ? "" : "1:" + legacyKey.trim(), "1", environment, "");
    }

    public AdminMfaSecretCryptography(String configuredKeys, String activeVersion, String environment) {
        this(configuredKeys, activeVersion, environment, "");
    }

    @Autowired
    public AdminMfaSecretCryptography(
            @Value("${app.admin-mfa.encryption-keys:}") String configuredKeys,
            @Value("${app.admin-mfa.active-key-version:1}") String activeVersion,
            @Value("${app.environment:development}") String environment,
            @Value("${app.admin-mfa.encryption-key:}") String legacyKey) {
        String effectiveKeyring = configuredKeys == null || configuredKeys.isBlank()
                ? (legacyKey == null || legacyKey.isBlank() ? "" : "1:" + legacyKey.trim())
                : configuredKeys;
        this.keys = parseKeys(effectiveKeyring);
        try {
            this.activeKeyVersion = Integer.parseInt(activeVersion);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("ADMIN_MFA_ACTIVE_KEY_VERSION must be a positive integer", exception);
        }
        if (this.activeKeyVersion < 1 || !keys.containsKey(this.activeKeyVersion)) {
            if ("production".equalsIgnoreCase(environment) || "prod".equalsIgnoreCase(environment)) {
                throw new IllegalStateException("The active administrator MFA encryption key version is not configured");
            }
        }
        if ("production".equalsIgnoreCase(environment) || "prod".equalsIgnoreCase(environment)) {
            requireKey(this.activeKeyVersion);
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
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(requireKey(activeKeyVersion), "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad(userId, purpose));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return new EncryptedSecret(Base64.getEncoder().encodeToString(encrypted),
                    Base64.getEncoder().encodeToString(nonce), activeKeyVersion);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to encrypt administrator MFA secret", exception);
        }
    }

    public boolean needsRotation(int storedKeyVersion) {
        return storedKeyVersion != activeKeyVersion;
    }

    public String decrypt(String userId, String purpose, String ciphertext, String encodedNonce, int keyVersion) {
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
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(requireKey(keyVersion), "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad(userId, purpose));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Unable to decrypt administrator MFA secret", exception);
        }
    }

    /** Compatibility overload for legacy version-1 ciphertext and existing callers. */
    public String decrypt(String userId, String purpose, String ciphertext, String encodedNonce) {
        return decrypt(userId, purpose, ciphertext, encodedNonce, 1);
    }

    private Map<Integer, byte[]> parseKeys(String configured) {
        Map<Integer, byte[]> parsed = new LinkedHashMap<>();
        if (configured == null || configured.isBlank()) return Map.of();
        for (String entry : configured.split(",")) {
            String[] parts = entry.trim().split(":", 2);
            if (parts.length != 2) throw new IllegalStateException("ADMIN_MFA_ENCRYPTION_KEYS entries must use version:base64 format");
            try {
                int version = Integer.parseInt(parts[0]);
                byte[] key = Base64.getDecoder().decode(parts[1]);
                if (version < 1 || key.length != 32 || parsed.putIfAbsent(version, key) != null) {
                    throw new IllegalStateException("MFA key versions must be unique positive integers with 32-byte keys");
                }
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("ADMIN_MFA_ENCRYPTION_KEYS contains an invalid version or Base64 key", exception);
            }
        }
        return Map.copyOf(parsed);
    }

    private byte[] requireKey(int version) {
        byte[] key = keys.get(version);
        if (key == null) {
            throw new IllegalStateException("Administrator MFA encryption key version " + version + " is not configured");
        }
        return key;
    }

    private byte[] aad(String userId, String purpose) {
        if (userId == null || userId.isBlank() || purpose == null || purpose.isBlank()) {
            throw new IllegalArgumentException("MFA encryption context is required");
        }
        return ("ShopSphere|admin-mfa|" + userId + "|" + purpose).getBytes(StandardCharsets.UTF_8);
    }

    public record EncryptedSecret(String ciphertext, String nonce, int keyVersion) { }
}
