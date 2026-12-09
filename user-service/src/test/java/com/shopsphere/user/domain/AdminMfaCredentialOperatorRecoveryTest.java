package com.shopsphere.user.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class AdminMfaCredentialOperatorRecoveryTest {
    @Test
    void recoveryClearsActiveAndPendingFactorsAndResetsReplayState() {
        AdminMfaCredential credential = new AdminMfaCredential("admin-1");
        credential.setPendingSecret("pending-cipher", "pending-nonce", 2, Instant.now().plusSeconds(600));
        credential.activate("active-cipher", "active-nonce", 2, 12345L);

        credential.setPendingSecret("next-cipher", "next-nonce", 3, Instant.now().plusSeconds(600));
        credential.disableForOperatorRecovery();

        assertFalse(credential.isEnabled());
        assertNull(credential.getSecretCiphertext());
        assertNull(credential.getSecretNonce());
        assertNull(credential.getPendingSecretCiphertext());
        assertNull(credential.getPendingSecretNonce());
        assertNull(credential.getPendingExpiresAt());
        assertEquals(1, credential.getSecretKeyVersion());
        assertEquals(1, credential.getPendingSecretKeyVersion());
        assertEquals(-1L, credential.getLastAcceptedTimeStep());
    }
}
