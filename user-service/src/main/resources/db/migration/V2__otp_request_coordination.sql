CREATE TABLE otp_request_locks (
                                   destination VARCHAR(190) NOT NULL,
                                   purpose VARCHAR(32) NOT NULL,
                                   last_requested_at_ms BIGINT NULL,

                                   PRIMARY KEY (destination, purpose)
) ENGINE = InnoDB;
