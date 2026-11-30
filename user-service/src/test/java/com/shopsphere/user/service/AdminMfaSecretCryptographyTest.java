package com.shopsphere.user.service;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class AdminMfaSecretCryptographyTest {
    private static final String TEST_KEY =
            Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void encryptsAndDecryptsSecretWithUserAndPurposeContext() {
        AdminMfaSecretCryptography cryptography =
                new AdminMfaSecretCryptography(TEST_KEY, "test");

        var encrypted = cryptography.encrypt("admin-1", "active", "SENSITIVE-TOTP-SECRET");

        assertNotEquals("SENSITIVE-TOTP-SECRET", encrypted.ciphertext());
        assertEquals("SENSITIVE-TOTP-SECRET",
                cryptography.decrypt("admin-1", "active",
                        encrypted.ciphertext(), encrypted.nonce()));
        assertThrows(IllegalStateException.class,
                () -> cryptography.decrypt("admin-2", "active",
                        encrypted.ciphertext(), encrypted.nonce()));
        assertThrows(IllegalStateException.class,
                () -> cryptography.decrypt("admin-1", "pending",
                        encrypted.ciphertext(), encrypted.nonce()));
    }

    @Test
    void usesFreshNonceForEveryEncryption() {
        AdminMfaSecretCryptography cryptography =
                new AdminMfaSecretCryptography(TEST_KEY, "test");

        var first = cryptography.encrypt("admin-1", "pending", "SAME-SECRET");
        var second = cryptography.encrypt("admin-1", "pending", "SAME-SECRET");

        assertNotEquals(first.nonce(), second.nonce());
        assertNotEquals(first.ciphertext(), second.ciphertext());
    }

    @Test
    void failsClosedWhenEncryptionKeyIsMissingOrMalformed() {
        AdminMfaSecretCryptography missing =
                new AdminMfaSecretCryptography("", "development");
        AdminMfaSecretCryptography malformed =
                new AdminMfaSecretCryptography("not-base64", "development");

        assertThrows(IllegalStateException.class,
                () -> missing.encrypt("admin-1", "active", "SECRET"));
        assertThrows(IllegalStateException.class,
                () -> malformed.encrypt("admin-1", "active", "SECRET"));
    }

    @Test
    void refusesInvalidProductionKeyAtConstruction() {
        assertThrows(IllegalStateException.class,
                () -> new AdminMfaSecretCryptography("", "production"));
    }
}
