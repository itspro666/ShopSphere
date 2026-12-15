package com.shopsphere.payment.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_reconciliation_audit",
       indexes = @Index(name = "idx_payment_recon_audit_order_created", columnList = "order_id,created_at"))
public class PaymentReconciliationAudit {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "payment_id", nullable = false, length = 36)
    private String paymentId;

    @Column(name = "order_id", nullable = false, length = 36)
    private String orderId;

    @Column(name = "actor_user_id", nullable = false, length = 36)
    private String actorUserId;

    @Column(name = "provider_payment_id", nullable = false, length = 100)
    private String providerPaymentId;

    @Column(name = "previous_status", nullable = false, length = 20)
    private String previousStatus;

    @Column(name = "resulting_status", nullable = false, length = 20)
    private String resultingStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PaymentReconciliationAudit() {}

    public PaymentReconciliationAudit(String paymentId, String orderId, String actorUserId,
                                      String providerPaymentId, String previousStatus,
                                      String resultingStatus) {
        this.id = UUID.randomUUID().toString();
        this.paymentId = paymentId;
        this.orderId = orderId;
        this.actorUserId = actorUserId;
        this.providerPaymentId = providerPaymentId;
        this.previousStatus = previousStatus;
        this.resultingStatus = resultingStatus;
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public String getPaymentId() { return paymentId; }
    public String getOrderId() { return orderId; }
    public String getActorUserId() { return actorUserId; }
    public String getProviderPaymentId() { return providerPaymentId; }
    public String getPreviousStatus() { return previousStatus; }
    public String getResultingStatus() { return resultingStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
