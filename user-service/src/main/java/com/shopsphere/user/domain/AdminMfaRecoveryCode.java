package com.shopsphere.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "admin_mfa_recovery_codes")
public class AdminMfaRecoveryCode {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "code_hash", nullable = false, length = 100)
    private String codeHash;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AdminMfaRecoveryCode() { }

    public AdminMfaRecoveryCode(String id, String userId, String codeHash) {
        this.id = id;
        this.userId = userId;
        this.codeHash = codeHash;
        this.createdAt = Instant.now();
    }

    public void consume(Instant now) {
        if (usedAt != null) throw new IllegalStateException("Recovery code has already been used");
        usedAt = now;
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getCodeHash() { return codeHash; }
    public Instant getUsedAt() { return usedAt; }
}
