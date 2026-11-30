-- A phone number must not be verified against multiple ShopSphere accounts.
-- MySQL permits multiple NULL values in a unique index.
ALTER TABLE users
    ADD CONSTRAINT uk_users_phone UNIQUE (phone);
