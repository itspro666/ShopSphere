CREATE TABLE admin_mfa_operator_recovery_requests (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    target_user_id VARCHAR(36) NOT NULL,
    requester_user_id VARCHAR(36) NOT NULL,
    approver_user_id VARCHAR(36) NULL,
    case_reference VARCHAR(64) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    approved_at TIMESTAMP(6) NULL,
    cancelled_at TIMESTAMP(6) NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    INDEX idx_admin_mfa_operator_recovery_status_expiry (status, expires_at),
    INDEX idx_admin_mfa_operator_recovery_target (target_user_id, status),
    CONSTRAINT fk_admin_mfa_operator_recovery_target FOREIGN KEY (target_user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_admin_mfa_operator_recovery_requester FOREIGN KEY (requester_user_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_admin_mfa_operator_recovery_approver FOREIGN KEY (approver_user_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT chk_admin_mfa_operator_recovery_status CHECK (status IN ('PENDING', 'APPROVED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT chk_admin_mfa_operator_recovery_actors CHECK (
        requester_user_id <> target_user_id AND
        (approver_user_id IS NULL OR (approver_user_id <> requester_user_id AND approver_user_id <> target_user_id))
    )
) ENGINE = InnoDB;
