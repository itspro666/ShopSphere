package com.shopsphere.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "admin_mfa_credentials")
public class AdminMfaCredential {
    @Id
    @Column(name = "user_id", length = 36)
    private String userId;

    @Column(name = "secret_ciphertext", length = 128)
    private String secretCiphertext;

    @Column(name = "secret_nonce", length = 32)
    private String secretNonce;

    @Column(name = "secret_key_version")
    private Integer secretKeyVersion;

    @Column(name = "pending_secret_ciphertext", length = 128)
    private String pendingSecretCiphertext;

    @Column(name = "pending_secret_nonce", length = 32)
    private String pendingSecretNonce;

    @Column(name = "pending_secret_key_version")
    private Integer pendingSecretKeyVersion;

    @Column(name = "pending_expires_at")
    private Instant pendingExpiresAt;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "legacy_sessions_revoked", nullable = false)
    private boolean legacySessionsRevoked;

    @Column(name = "last_accepted_time_step", nullable = false)
    private long lastAcceptedTimeStep = -1L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "row_version", nullable = false)
    private long rowVersion;

    protected AdminMfaCredential() { }

    public AdminMfaCredential(String userId) {
        this.userId = userId;
        this.enabled = false;
        this.lastAcceptedTimeStep = -1L;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void setPendingSecret(String ciphertext, String nonce, int keyVersion, Instant expiresAt) {
        this.pendingSecretCiphertext = ciphertext;
        this.pendingSecretNonce = nonce;
        this.pendingSecretKeyVersion = keyVersion;
        this.pendingExpiresAt = expiresAt;
        this.updatedAt = Instant.now();
    }

    public void activate(String ciphertext, String nonce, int keyVersion, long acceptedStep) {
        this.secretCiphertext = ciphertext;
        this.secretNonce = nonce;
        this.secretKeyVersion = keyVersion;
        this.pendingSecretCiphertext = null;
        this.pendingSecretNonce = null;
        this.pendingSecretKeyVersion = null;
        this.pendingExpiresAt = null;
        this.lastAcceptedTimeStep = acceptedStep;
        this.enabled = true;
        this.updatedAt = Instant.now();
    }

    public void disableForOperatorRecovery() {
        this.secretCiphertext = null;
        this.secretNonce = null;
        this.secretKeyVersion = null;
        this.pendingSecretCiphertext = null;
        this.pendingSecretNonce = null;
        this.pendingSecretKeyVersion = null;
        this.pendingExpiresAt = null;
        this.enabled = false;
        this.lastAcceptedTimeStep = -1L;
        this.updatedAt = Instant.now();
    }

    public void acceptTimeStep(long step) {
        this.lastAcceptedTimeStep = step;
        this.updatedAt = Instant.now();
    }

    public String getUserId() { return userId; }
    public String getSecretCiphertext() { return secretCiphertext; }
    public String getSecretNonce() { return secretNonce; }
    public Integer getSecretKeyVersion() { return secretKeyVersion == null ? 1 : secretKeyVersion; }
    public String getPendingSecretCiphertext() { return pendingSecretCiphertext; }
    public String getPendingSecretNonce() { return pendingSecretNonce; }
    public Integer getPendingSecretKeyVersion() { return pendingSecretKeyVersion == null ? 1 : pendingSecretKeyVersion; }
    public Instant getPendingExpiresAt() { return pendingExpiresAt; }
    public boolean isEnabled() { return enabled; }
    public boolean isLegacySessionsRevoked() { return legacySessionsRevoked; }
    public void markLegacySessionsRevoked() {
        this.legacySessionsRevoked = true;
        this.updatedAt = Instant.now();
    }
    public long getLastAcceptedTimeStep() { return lastAcceptedTimeStep; }
}
