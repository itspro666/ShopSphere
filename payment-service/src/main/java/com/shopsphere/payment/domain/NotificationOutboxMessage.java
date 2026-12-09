package com.shopsphere.payment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_outbox", indexes = @Index(
        name = "idx_notification_outbox_due", columnList = "status,next_attempt_at,created_at"))
public class NotificationOutboxMessage {
    @Id @Column(length = 36) private String id;
    @Column(nullable = false, length = 190) private String recipient;
    @Column(nullable = false, length = 200) private String subject;
    @Column(nullable = false, columnDefinition = "TEXT") private String body;
    @Column(nullable = false, length = 20) private String status;
    @Column(nullable = false) private int attempts;
    @Column(name = "next_attempt_at", nullable = false) private Instant nextAttemptAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "sent_at") private Instant sentAt;
    @Column(name = "claim_token", length = 36) private String claimToken;
    @Column(name = "last_error_code", length = 100) private String lastErrorCode;

    protected NotificationOutboxMessage() { }

    public NotificationOutboxMessage(String recipient, String subject, String body) {
        this.id = UUID.randomUUID().toString();
        this.recipient = recipient; this.subject = subject; this.body = body;
        this.status = "PENDING"; this.attempts = 0;
        this.createdAt = Instant.now(); this.nextAttemptAt = this.createdAt;
    }

    public String getId() { return id; }
    public String getRecipient() { return recipient; }
    public String getSubject() { return subject; }
    public String getBody() { return body; }
    public int getAttempts() { return attempts; }
    public String getStatus() { return status; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
    public String getClaimToken() { return claimToken; }
    public String getLastErrorCode() { return lastErrorCode; }

    public String claim() {
        this.status = "SENDING";
        this.attempts++;
        this.nextAttemptAt = Instant.now().plusSeconds(600);
        this.claimToken = UUID.randomUUID().toString();
        return this.claimToken;
    }
    public boolean markSent(String expectedClaimToken) {
        if (!"SENDING".equals(this.status) || expectedClaimToken == null
                || !expectedClaimToken.equals(this.claimToken)) return false;
        this.status = "SENT";
        this.sentAt = Instant.now();
        this.lastErrorCode = null;
        this.claimToken = null;
        return true;
    }
    public boolean markFailed(String expectedClaimToken, String safeErrorCode) {
        if (!"SENDING".equals(this.status) || expectedClaimToken == null
                || !expectedClaimToken.equals(this.claimToken)) return false;
        this.lastErrorCode = safeErrorCode;
        this.claimToken = null;
        if (this.attempts >= 8) { this.status = "DEAD"; return true; }
        this.status = "RETRY";
        long delaySeconds = Math.min(21_600L, 30L * (1L << Math.min(this.attempts - 1, 10)));
        this.nextAttemptAt = Instant.now().plusSeconds(delaySeconds);
        return true;
    }
    public void requeueDead() {
        if (!"DEAD".equals(this.status)) throw new IllegalStateException("Only dead notifications can be replayed");
        this.status = "PENDING"; this.attempts = 0;
        this.nextAttemptAt = Instant.now(); this.lastErrorCode = null; this.claimToken = null;
    }
}
