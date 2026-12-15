CREATE TABLE whatsapp_phone_verification_challenges (
    challenge_hash CHAR(64) NOT NULL PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    consumed_at TIMESTAMP(6) NULL,
    INDEX idx_whatsapp_phone_challenge_user (user_id, created_at),
    INDEX idx_whatsapp_phone_challenge_expiry (expires_at),
    CONSTRAINT fk_whatsapp_phone_challenge_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE = InnoDB;
