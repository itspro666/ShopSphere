CREATE TABLE admin_mfa_credentials (
    user_id VARCHAR(36) NOT NULL PRIMARY KEY,
    secret_ciphertext VARCHAR(128) NULL,
    secret_nonce VARCHAR(32) NULL,
    pending_secret_ciphertext VARCHAR(128) NULL,
    pending_secret_nonce VARCHAR(32) NULL,
    pending_expires_at TIMESTAMP(6) NULL,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    legacy_sessions_revoked BOOLEAN NOT NULL DEFAULT FALSE,
    last_accepted_time_step BIGINT NOT NULL DEFAULT -1,
    row_version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_admin_mfa_credentials_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_admin_mfa_active_secret
        CHECK ((enabled = FALSE) OR
               (secret_ciphertext IS NOT NULL AND secret_nonce IS NOT NULL))
) ENGINE = InnoDB;

CREATE TABLE admin_mfa_recovery_codes (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    code_hash VARCHAR(100) NOT NULL,
    used_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_admin_mfa_recovery_user_used (user_id, used_at),
    CONSTRAINT fk_admin_mfa_recovery_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE admin_mfa_audit_events (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    source VARCHAR(32) NOT NULL,
    occurred_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_admin_mfa_audit_user_time (user_id, occurred_at),
    CONSTRAINT fk_admin_mfa_audit_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE = InnoDB;
