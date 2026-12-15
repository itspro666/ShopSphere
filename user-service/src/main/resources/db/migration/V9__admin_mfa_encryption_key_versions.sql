-- Existing ciphertext was encrypted with the original single configured key.
-- Version 1 is therefore assigned to all existing rows; never rewrite V8.
ALTER TABLE admin_mfa_credentials
    ADD COLUMN secret_key_version INT NULL AFTER secret_nonce,
    ADD COLUMN pending_secret_key_version INT NULL AFTER pending_secret_nonce;

UPDATE admin_mfa_credentials
SET secret_key_version = CASE WHEN secret_ciphertext IS NULL THEN NULL ELSE 1 END,
    pending_secret_key_version = CASE WHEN pending_secret_ciphertext IS NULL THEN NULL ELSE 1 END;

ALTER TABLE admin_mfa_credentials
    MODIFY COLUMN secret_key_version INT NULL,
    MODIFY COLUMN pending_secret_key_version INT NULL;

ALTER TABLE admin_mfa_credentials
    ADD CONSTRAINT chk_admin_mfa_active_key_version
        CHECK ((secret_ciphertext IS NULL AND secret_key_version IS NULL)
            OR (secret_ciphertext IS NOT NULL AND secret_key_version IS NOT NULL AND secret_key_version >= 1)),
    ADD CONSTRAINT chk_admin_mfa_pending_key_version
        CHECK ((pending_secret_ciphertext IS NULL AND pending_secret_key_version IS NULL)
            OR (pending_secret_ciphertext IS NOT NULL AND pending_secret_key_version IS NOT NULL AND pending_secret_key_version >= 1));
