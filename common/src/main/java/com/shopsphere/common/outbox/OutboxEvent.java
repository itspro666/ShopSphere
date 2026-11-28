package com.shopsphere.common.outbox;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;

import java.sql.Types;
import java.time.Instant;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {
    @Id @Column(length = 36)
    private String id;
    @Column(nullable = false, length = 120)
    private String topic;
    @Column(name = "aggregate_key", nullable = false, length = 100)
    private String aggregateKey;
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String payload;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "published_at")
    private Instant publishedAt;
    @Column(nullable = false)
    private int attempts;
    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;
    @Column(name = "claimed_until")
    private Instant claimedUntil;
    @Column(name = "claim_token", length = 36)
    private String claimToken;
    @Column(name = "dead_lettered_at")
    private Instant deadLetteredAt;
    @Column(name = "last_error_code", length = 120)
    private String lastErrorCode;

    protected OutboxEvent() {}

    public OutboxEvent(String id, String topic, String aggregateKey, String payload) {
        this.id = id;
        this.topic = topic;
        this.aggregateKey = aggregateKey;
        this.payload = payload;
        this.createdAt = Instant.now();
        this.nextAttemptAt = this.createdAt;
    }

    public String getId() { return id; }
    public String getTopic() { return topic; }
    public String getAggregateKey() { return aggregateKey; }
    public String getPayload() { return payload; }
    public int getAttempts() { return attempts; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDeadLetteredAt() { return deadLetteredAt; }
    public String getLastErrorCode() { return lastErrorCode; }

    public void claim(String token, Instant leaseUntil) {
        this.claimToken = token;
        this.claimedUntil = leaseUntil;
        this.attempts++;
    }

    public void requeueDead() {
        if (deadLetteredAt == null) {
            throw new IllegalStateException("Only dead-lettered outbox events can be replayed");
        }
        deadLetteredAt = null;
        attempts = 0;
        nextAttemptAt = Instant.now();
        claimedUntil = null;
        claimToken = null;
        lastErrorCode = null;
    }
}
