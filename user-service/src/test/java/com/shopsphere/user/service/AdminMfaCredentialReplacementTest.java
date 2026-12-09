package com.shopsphere.user.service;

import com.shopsphere.user.domain.AdminMfaCredential;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class AdminMfaCredentialReplacementTest {

    @Test
    void activationPromotesNewSecretAndClearsPendingReplacementMaterial() {
        AdminMfaCredential credential = new AdminMfaCredential("admin-1");
        credential.setPendingSecret("pending-ciphertext", "pending-nonce", 2,
                Instant.now().plusSeconds(600));

        credential.activate("replacement-ciphertext", "replacement-nonce", 3, 12345L);

        assertTrue(credential.isEnabled());
        assertEquals("replacement-ciphertext", credential.getSecretCiphertext());
        assertEquals("replacement-nonce", credential.getSecretNonce());
        assertEquals(3, credential.getSecretKeyVersion());
        assertNull(credential.getPendingSecretCiphertext());
        assertNull(credential.getPendingSecretNonce());
        assertNull(credential.getPendingExpiresAt());
    }

    @Test
    void pendingReplacementDoesNotChangeTheCurrentlyActiveFactor() {
        AdminMfaCredential credential = new AdminMfaCredential("admin-1");
        credential.activate("old-active-ciphertext", "old-active-nonce", 1, 100L);

        credential.setPendingSecret("new-pending-ciphertext", "new-pending-nonce", 2,
                Instant.now().plusSeconds(600));

        assertEquals("old-active-ciphertext", credential.getSecretCiphertext());
        assertEquals("old-active-nonce", credential.getSecretNonce());
        assertEquals(1, credential.getSecretKeyVersion());
        assertEquals("new-pending-ciphertext", credential.getPendingSecretCiphertext());
        assertEquals(2, credential.getPendingSecretKeyVersion());
    }
}
