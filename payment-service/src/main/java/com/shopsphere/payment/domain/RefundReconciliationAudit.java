package com.shopsphere.payment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refund_reconciliation_audit")
public class RefundReconciliationAudit {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "payment_id", nullable = false, length = 36)
    private String paymentId;

    @Column(name = "order_id", nullable = false, length = 36)
    private String orderId;

    @Column(name = "actor_user_id", nullable = false, length = 36)
    private String actorUserId;

    @Column(name = "action", nullable = false, length = 30)
    private String action;

    @Column(name = "previous_refund_id", length = 100)
    private String previousRefundId;

    @Column(name = "resulting_refund_id", length = 100)
    private String resultingRefundId;

    @Column(name = "idempotency_key", length = 36)
    private String idempotencyKey;

    @Column(name = "previous_status", nullable = false, length = 20)
    private String previousStatus;

    @Column(name = "resulting_status", nullable = false, length = 20)
    private String resultingStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RefundReconciliationAudit() {}

    public RefundReconciliationAudit(String paymentId, String orderId, String actorUserId,
                                     String action, String previousRefundId,
                                     String resultingRefundId, String idempotencyKey,
                                     String previousStatus, String resultingStatus) {
        this.id = UUID.randomUUID().toString();
        this.paymentId = paymentId;
        this.orderId = orderId;
        this.actorUserId = actorUserId;
        this.action = action;
        this.previousRefundId = previousRefundId;
        this.resultingRefundId = resultingRefundId;
        this.idempotencyKey = idempotencyKey;
        this.previousStatus = previousStatus;
        this.resultingStatus = resultingStatus;
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public String getPaymentId() { return paymentId; }
    public String getOrderId() { return orderId; }
    public String getActorUserId() { return actorUserId; }
    public String getAction() { return action; }
    public String getPreviousRefundId() { return previousRefundId; }
    public String getResultingRefundId() { return resultingRefundId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getPreviousStatus() { return previousStatus; }
    public String getResultingStatus() { return resultingStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
