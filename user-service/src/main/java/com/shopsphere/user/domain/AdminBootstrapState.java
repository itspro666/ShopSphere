package com.shopsphere.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "admin_bootstrap_state")
public class AdminBootstrapState {

    @Id
    private Integer id;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "admin_user_id", length = 36, unique = true)
    private String adminUserId;

    protected AdminBootstrapState() {
    }

    public AdminBootstrapState(Integer id) {
        this.id = id;
    }

    public boolean isCompleted() {
        return completedAt != null;
    }

    public void completeFor(UserAccount admin, Instant completedAt) {
        if (isCompleted()) {
            throw new IllegalStateException("Initial admin provisioning has already been consumed");
        }
        this.adminUserId = admin.getId();
        this.completedAt = completedAt;
    }
}
