package com.shopsphere.payment.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.Instant;

@Entity
@Table(name = "payments", uniqueConstraints = {
        @UniqueConstraint(name = "uk_payment_order", columnNames = "order_id"),
        @UniqueConstraint(name = "uk_payment_provider_order", columnNames = "provider_order_id")
})
public class PaymentRecord {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "order_id", nullable = false, length = 36)
    private String orderId;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "user_email", nullable = false, length = 190)
    private String userEmail;

    @Column(nullable = false, length = 20)
    private String method;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @JdbcTypeCode(Types.CHAR)
    @Column(nullable = false, columnDefinition = "CHAR(3)")
    private String currency;

    @Column(name = "provider_order_id", length = 100)
    private String providerOrderId;

    @Column(name = "provider_payment_id", length = 100)
    private String providerPaymentId;

    @Column(name = "refund_status", nullable = false, length = 20)
    private String refundStatus = "NOT_REQUIRED";

    @Column(name = "refund_provider_id", length = 100)
    private String refundProviderId;

    @Column(name = "refund_idempotency_key", length = 36)
    private String refundIdempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PaymentRecord() {}

    public PaymentRecord(String orderId, String userId, String email, String method,
                         BigDecimal amount, String currency) {
        this.id = java.util.UUID.randomUUID().toString();
        this.orderId = orderId;
        this.userId = userId;
        this.userEmail = email;
        this.method = method;
        this.amount = amount;
        this.currency = currency;
        this.status = "CREATING";
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public String getOrderId() { return orderId; }
    public String getUserId() { return userId; }
    public String getUserEmail() { return userEmail; }
    public String getMethod() { return method; }
    public String getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getProviderOrderId() { return providerOrderId; }
    public String getProviderPaymentId() { return providerPaymentId; }
    public String getRefundStatus() { return refundStatus; }
    public String getRefundProviderId() { return refundProviderId; }
    public String getRefundIdempotencyKey() { return refundIdempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }

    public void providerOrder(String id) {
        this.providerOrderId = id;
        this.status = "PENDING";
    }

    public void codPending() { this.status = "COD_PENDING"; }

    public void captured(String paymentId) {
        this.providerPaymentId = paymentId;
        this.status = "CAPTURED";
    }

    public void failed() { this.status = "FAILED"; }

    public void beginRefund(String idempotencyKey) {
        if (!"CAPTURED".equals(this.status) || this.providerPaymentId == null) {
            throw new IllegalStateException("Only a captured payment can be refunded");
        }
        if ("SUBMITTED".equals(this.refundStatus) || "PROCESSED".equals(this.refundStatus)) return;
        if ("FAILED".equals(this.refundStatus)) {
            throw new IllegalStateException("A failed refund requires an explicit new refund operation");
        }
        if (this.refundIdempotencyKey != null && !this.refundIdempotencyKey.equals(idempotencyKey)) {
            throw new IllegalStateException("Refund idempotency key cannot be changed");
        }
        this.refundIdempotencyKey = idempotencyKey;
        this.refundStatus = "PENDING";
    }

    public void refundSubmitted(String refundId) {
        if ("SUBMITTED".equals(this.refundStatus)
                || "PROCESSED".equals(this.refundStatus)
                || "FAILED".equals(this.refundStatus)) {
            requireMatchingRefund(refundId);
            return;
        }
        if (!"PENDING".equals(this.refundStatus)) {
            throw new IllegalStateException("Refund is not pending");
        }
        this.refundProviderId = refundId;
        this.refundStatus = "SUBMITTED";
    }

    public void refundProcessed(String refundId) {
        requireMatchingRefund(refundId);
        this.refundStatus = "PROCESSED";
    }

    public void refundFailed(String refundId) {
        requireMatchingRefund(refundId);
        if (!"PROCESSED".equals(this.refundStatus)) {
            this.refundStatus = "FAILED";
        }
    }

    public void beginExplicitRefundRetry(String newIdempotencyKey) {
        if (!"CAPTURED".equals(this.status) || this.providerPaymentId == null) {
            throw new IllegalStateException("Only a captured payment can be refunded");
        }
        if (!"FAILED".equals(this.refundStatus) || this.refundProviderId == null) {
            throw new IllegalStateException("Only a provider-confirmed failed refund can be retried");
        }
        if (newIdempotencyKey == null || newIdempotencyKey.isBlank()
                || newIdempotencyKey.equals(this.refundIdempotencyKey)) {
            throw new IllegalArgumentException("A new refund attempt requires a new idempotency key");
        }
        this.refundProviderId = null;
        this.refundIdempotencyKey = newIdempotencyKey;
        this.refundStatus = "PENDING";
    }

    public void reconcileRefund(String refundId, String providerStatus) {
        requireMatchingRefund(refundId);
        String normalized = providerStatus == null ? "" : providerStatus.toLowerCase(java.util.Locale.ROOT);
        if ("processed".equals(normalized)) {
            this.refundStatus = "PROCESSED";
        } else if ("failed".equals(normalized)) {
            if (!"PROCESSED".equals(this.refundStatus)) this.refundStatus = "FAILED";
        } else if ("pending".equals(normalized)) {
            if (!"PROCESSED".equals(this.refundStatus) && !"FAILED".equals(this.refundStatus)) {
                this.refundStatus = "SUBMITTED";
            }
        } else {
            throw new IllegalArgumentException("Provider returned an unsupported refund status");
        }
    }

    private void requireMatchingRefund(String refundId) {
        if (this.refundProviderId == null || !this.refundProviderId.equals(refundId)) {
            throw new IllegalArgumentException("Refund webhook does not match the recorded refund");
        }
    }
}
