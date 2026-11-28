CREATE TABLE admin_bootstrap_state (
    id INT NOT NULL,
    completed_at TIMESTAMP(6) NULL,
    admin_user_id VARCHAR(36) NULL,
    CONSTRAINT pk_admin_bootstrap_state PRIMARY KEY (id),
    CONSTRAINT chk_admin_bootstrap_singleton CHECK (id = 1),
    CONSTRAINT uk_admin_bootstrap_admin_user UNIQUE (admin_user_id),
    CONSTRAINT fk_admin_bootstrap_admin_user
        FOREIGN KEY (admin_user_id) REFERENCES users(id)
) ENGINE = InnoDB;

INSERT INTO admin_bootstrap_state (id, completed_at, admin_user_id)
VALUES (1, NULL, NULL);
