ALTER TABLE notification_outbox
    ADD COLUMN claim_token VARCHAR(36) NULL;
