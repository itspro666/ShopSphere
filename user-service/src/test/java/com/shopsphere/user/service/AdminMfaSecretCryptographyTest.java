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
    void decryptsPreviousKeyVersionAndEncryptsWithConfiguredActiveVersion() {
        String oldKey = Base64.getEncoder().encodeToString(new byte[32]);
        byte[] newKeyBytes = new byte[32];
        newKeyBytes[0] = 7;
        String newKey = Base64.getEncoder().encodeToString(newKeyBytes);

        AdminMfaSecretCryptography oldKeyCryptography =
                new AdminMfaSecretCryptography(oldKey, "test");
        var oldCiphertext = oldKeyCryptography.encrypt("admin-1", "active", "ROTATABLE-SECRET");

        AdminMfaSecretCryptography rotatedKeyring =
                new AdminMfaSecretCryptography("1:" + oldKey + ",2:" + newKey, "2", "test");
        assertEquals(1, oldCiphertext.keyVersion());
        assertTrue(rotatedKeyring.needsRotation(oldCiphertext.keyVersion()));
        assertEquals("ROTATABLE-SECRET", rotatedKeyring.decrypt("admin-1", "active",
                oldCiphertext.ciphertext(), oldCiphertext.nonce(), oldCiphertext.keyVersion()));

        var newCiphertext = rotatedKeyring.encrypt("admin-1", "active", "ROTATABLE-SECRET");
        assertEquals(2, newCiphertext.keyVersion());
        assertFalse(rotatedKeyring.needsRotation(newCiphertext.keyVersion()));
        assertEquals("ROTATABLE-SECRET", rotatedKeyring.decrypt("admin-1", "active",
                newCiphertext.ciphertext(), newCiphertext.nonce(), newCiphertext.keyVersion()));
    }

    @Test
    void rejectsMalformedVersionedKeyring() {
        assertThrows(IllegalStateException.class,
                () -> new AdminMfaSecretCryptography("2:not-base64", "2", "test"));
        assertThrows(IllegalStateException.class,
                () -> new AdminMfaSecretCryptography("1:" + TEST_KEY, "3", "production"));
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
