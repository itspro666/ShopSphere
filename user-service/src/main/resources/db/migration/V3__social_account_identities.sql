CREATE TABLE social_accounts (
    id VARCHAR(36) PRIMARY KEY,
    provider VARCHAR(20) NOT NULL,
    provider_subject VARCHAR(190) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    provider_email VARCHAR(190) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_social_provider_subject UNIQUE (provider, provider_subject),
    INDEX idx_social_user_id (user_id),
    CONSTRAINT fk_social_accounts_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE
);
