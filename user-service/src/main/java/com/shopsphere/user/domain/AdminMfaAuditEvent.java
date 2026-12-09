package com.shopsphere.user.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "admin_mfa_audit_events")
public class AdminMfaAuditEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(nullable = false, length = 32)
    private String source;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected AdminMfaAuditEvent() { }

    public AdminMfaAuditEvent(String userId, String eventType, String source) {
        this.userId = userId;
        this.eventType = eventType;
        this.source = source;
        this.occurredAt = Instant.now();
    }
}
