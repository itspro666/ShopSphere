package com.shopsphere.order.domain;

import com.shopsphere.order.api.OrderDtos.AddressRequest;
import com.shopsphere.order.api.OrderDtos.AddressView;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "orders",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_order_user_idempotency",
                columnNames = {"user_id", "idempotency_key"}
        )
)
public class CustomerOrder {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "user_email", nullable = false, length = 190)
    private String userEmail;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "payment_method", nullable = false, length = 20)
    private String paymentMethod;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @JdbcTypeCode(Types.CHAR)
    @Column(nullable = false, columnDefinition = "CHAR(3)")
    private String currency;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", length = 64, updatable = false)
    private String requestFingerprint;

    @Column(name = "cart_revision", updatable = false)
    private Long cartRevision;

    @Column(name = "provider_order_id", length = 100)
    private String providerOrderId;

    @Column(name = "payment_key_id", length = 100)
    private String paymentKeyId;

    @Column(name = "failure_reason", length = 300)
    private String failureReason;

    @Column(name = "cancellation_reason", length = 300)
    private String cancellationReason;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    // Immutable order-time delivery snapshot. Contact phone is sourced from User Service.
    @Column(name = "delivery_recipient", length = 100, updatable = false)
    private String deliveryRecipient;

    @Column(name = "delivery_phone", length = 30, updatable = false)
    private String deliveryPhone;

    @Column(name = "delivery_address_line1", length = 180, updatable = false)
    private String deliveryAddressLine1;

    @Column(name = "delivery_address_line2", length = 180, updatable = false)
    private String deliveryAddressLine2;

    @Column(name = "delivery_city", length = 80, updatable = false)
    private String deliveryCity;

    @Column(name = "delivery_state", length = 80, updatable = false)
    private String deliveryState;

    @Column(name = "delivery_postal_code", length = 6, updatable = false)
    private String deliveryPostalCode;

    @Column(name = "delivery_country", length = 80, updatable = false)
    private String deliveryCountry;

    @Column(name = "delivery_landmark", length = 180, updatable = false)
    private String deliveryLandmark;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderLine> items = new ArrayList<>();

    protected CustomerOrder() {
        // Required by JPA.
    }

    /** Retained for existing domain tests and older internal callers. */
    public CustomerOrder(String userId, String userEmail, String paymentMethod,
                         BigDecimal total, String idempotencyKey) {
        this(userId, userEmail, paymentMethod, total, idempotencyKey, null, null, null, null);
    }

    public CustomerOrder(String userId, String userEmail, String paymentMethod,
                         BigDecimal total, String idempotencyKey, AddressRequest address,
                         String verifiedDeliveryPhone, String requestFingerprint, Long cartRevision) {
        this.id = UUID.randomUUID().toString();
        this.userId = userId;
        this.userEmail = userEmail;
        this.paymentMethod = paymentMethod;
        this.totalAmount = total;
        this.currency = "INR";
        this.status = "PENDING_INVENTORY";
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.cartRevision = cartRevision;
        if (address != null) {
            this.deliveryRecipient = address.recipientName();
            this.deliveryPhone = verifiedDeliveryPhone;
            this.deliveryAddressLine1 = address.addressLine1();
            this.deliveryAddressLine2 = address.addressLine2();
            this.deliveryCity = address.city();
            this.deliveryState = address.state();
            this.deliveryPostalCode = address.postalCode();
            this.deliveryCountry = address.country();
            this.deliveryLandmark = address.landmark();
        }
        this.createdAt = Instant.now();
    }

    public void addItem(String productId, String name, int quantity, BigDecimal unitPrice) {
        items.add(new OrderLine(this, productId, name, quantity, unitPrice));
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getUserEmail() { return userEmail; }
    public String getStatus() { return status; }
    public String getPaymentMethod() { return paymentMethod; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getCurrency() { return currency; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public Long getCartRevision() { return cartRevision; }
    public String getProviderOrderId() { return providerOrderId; }
    public String getPaymentKeyId() { return paymentKeyId; }
    public String getFailureReason() { return failureReason; }
    public String getCancellationReason() { return cancellationReason; }
    public Instant getCancelledAt() { return cancelledAt; }
    public Instant getCreatedAt() { return createdAt; }
    public List<OrderLine> getItems() { return items; }

    public AddressView getDeliveryAddress() {
        if (deliveryAddressLine1 == null) return null;
        return new AddressView(
                deliveryRecipient,
                deliveryPhone,
                deliveryAddressLine1,
                deliveryAddressLine2,
                deliveryCity,
                deliveryState,
                deliveryPostalCode,
                deliveryCountry,
                deliveryLandmark
        );
    }

    public void awaitingPayment(String providerOrderId, String keyId) {
        this.providerOrderId = providerOrderId;
        this.paymentKeyId = keyId;
        this.status = "AWAITING_PAYMENT";
    }

    public void paymentPending() { this.status = "PAYMENT_PENDING"; }
    public void confirm() { this.status = "CONFIRMED"; }

    public void cancel(String reason) {
        this.status = "CANCELLED";
        this.failureReason = reason;
        this.cancelledAt = Instant.now();
    }

    /**
     * Customer cancellation is intentionally limited to COD orders before confirmation.
     * Captured online payments and confirmed reservations require a separate refund/return
     * workflow; allowing cancellation here would risk releasing stock or losing captured funds.
     */
    public void cancelByCustomer(String reason) {
        if (!"COD".equals(paymentMethod)) {
            throw new IllegalStateException("Online-payment orders cannot be cancelled through this flow");
        }
        if (!"PENDING_INVENTORY".equals(status) && !"PAYMENT_PENDING".equals(status)) {
            throw new IllegalStateException("This order can no longer be cancelled by the customer");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A cancellation reason is required");
        }
        this.status = "CANCELLED";
        this.cancellationReason = reason.trim();
        this.failureReason = reason.trim();
        this.cancelledAt = Instant.now();
    }

    public void codConfirmed() { this.status = "CONFIRMED"; }
}
